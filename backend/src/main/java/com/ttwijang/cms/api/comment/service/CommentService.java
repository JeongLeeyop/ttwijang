package com.ttwijang.cms.api.comment.service;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.provider.OAuth2Authentication;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.ttwijang.cms.api.comment.dto.CommentDto;
import com.ttwijang.cms.api.comment.dto.mapper.CommentMapper;
import com.ttwijang.cms.api.comment.dto.search.CommentSearch;
import com.ttwijang.cms.api.comment.exception.CommentNotFoundException;
import com.ttwijang.cms.api.comment.repository.CommentRepository;
import com.ttwijang.cms.api.post.exception.PostAccessDenyException;
import com.ttwijang.cms.api.post.exception.PostNotFoundException;
import com.ttwijang.cms.api.post.repository.PostRepository;
import com.ttwijang.cms.api.user.exception.UserNotFoundException;
import com.ttwijang.cms.api.user.repository.UserRepository;
import com.ttwijang.cms.entity.Comment;
import com.ttwijang.cms.entity.Post;
import com.ttwijang.cms.entity.User;
import com.ttwijang.cms.oauth.SinghaUser;

import lombok.AllArgsConstructor;

public interface CommentService {
    Page<CommentDto.Detail> list(Pageable pageable, CommentSearch commentSearch);
    void add(CommentDto.Add addDto, UserDetails userDetail);
    void add(CommentDto.Add addDto, SinghaUser authUser);
    void update(Comment comment, CommentDto.Update updateDto);
    void delete(Comment comment);
    void clientUpdate(String uid, CommentDto.Update updateDto, SinghaUser authUser);
    void clientDelete(String uid, SinghaUser authUser);
}

@Service
@AllArgsConstructor
class CommentServiceImpl implements CommentService {
    private final CommentRepository commentRepository;
    private final PostRepository postRepository;
    private final UserRepository userRepository;
    private final com.ttwijang.cms.api.team.repository.TeamRepository teamRepository;
    private final com.ttwijang.cms.api.team.repository.TeamMemberRepository teamMemberRepository;
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    @Override
    public Page<CommentDto.Detail> list(Pageable pageable, CommentSearch commentSearch) {
        return commentRepository.findAll(commentSearch.search(), pageable).map(data -> CommentMapper.INSTANCE.entityToDetailDto(data));
    }

    @Override
    public void add(CommentDto.Add addDto, @AuthenticationPrincipal UserDetails userDetail) {
        if (userDetail == null || userDetail.getUsername() == null) throw new UserNotFoundException("잘못된 접근입니다.");
        User user = userRepository.findByUserId(userDetail.getUsername().toString()).orElseThrow(() -> new UserNotFoundException("잘못된 접근입니다."));

        Comment comment = CommentMapper.INSTANCE.addDtoToEntity(addDto);
        Post post = postRepository.findById(addDto.getPostUid()).orElseThrow(() -> new PostNotFoundException());
        comment.setUserUid(user.getUid());
        comment.setPostUid(post.getUid());
        
        if (!StringUtils.hasText(addDto.getWriter())) comment.setWriter(user.getActualName());
        if (StringUtils.hasText(addDto.getPassword())) comment.setPassword(passwordEncoder.encode(addDto.getPassword()));

        if (StringUtils.hasText(addDto.getParentUid())) {
            Comment parentComment = commentRepository.findById(addDto.getParentUid()).orElseThrow(() -> new CommentNotFoundException());
            comment.setParentUid(parentComment.getUid());
            comment.setViewOrder(parentComment.getViewOrder());
            comment.setDepth(parentComment.getDepth() + 1);
        } else {
            int viewOrder = 1;
            Optional<Comment> optional = commentRepository.findTopByOrderByViewOrderDesc();
            if (optional.isPresent()) viewOrder = comment.getViewOrder() + 1;
            comment.setParentUid(null);
            comment.setViewOrder(viewOrder);
            comment.setDepth(1);
        }

        commentRepository.save(comment);
    }

    @Override
    public void update(Comment comment, CommentDto.Update updateDto) {
        comment = CommentMapper.INSTANCE.updateDtoToEntity(updateDto, comment);
        if (StringUtils.hasText(updateDto.getPassword())) comment.setPassword(passwordEncoder.encode(updateDto.getPassword()));
        
        commentRepository.save(comment);
    }

    @Override
    public void delete(Comment comment) {
        commentRepository.delete(comment);        
    }

    @Override
    public void add(CommentDto.Add addDto, SinghaUser authUser) {
        if (authUser == null || authUser.getUser() == null) throw new UserNotFoundException("잘못된 접근입니다.");
        User user = authUser.getUser();

        Comment comment = CommentMapper.INSTANCE.addDtoToEntity(addDto);
        Post post = postRepository.findById(addDto.getPostUid()).orElseThrow(() -> new PostNotFoundException());
        // 팀 게시글 댓글은 그 팀 소속만(2026-12-04) — 예전엔 로그인만 하면 아무 팀 게시글에 댓글을 달 수 있었다
        if (StringUtils.hasText(post.getTeamUid()) && !isTeamMember(post.getTeamUid(), user.getUid())) {
            throw new PostAccessDenyException();
        }
        comment.setUserUid(user.getUid());
        comment.setPostUid(post.getUid());

        // 작성자명은 실명 고정 — 클라이언트가 보낸 writer로 다른 사람(예: "운영자")을 사칭할 수 있었다
        comment.setWriter(user.getActualName());
        if (StringUtils.hasText(addDto.getPassword())) comment.setPassword(passwordEncoder.encode(addDto.getPassword()));

        if (StringUtils.hasText(addDto.getParentUid())) {
            Comment parentComment = commentRepository.findById(addDto.getParentUid()).orElseThrow(() -> new CommentNotFoundException());
            comment.setParentUid(parentComment.getUid());
            comment.setViewOrder(parentComment.getViewOrder());
            comment.setDepth(parentComment.getDepth() + 1);
        } else {
            int viewOrder = 1;
            Optional<Comment> optional = commentRepository.findTopByOrderByViewOrderDesc();
            if (optional.isPresent()) viewOrder = optional.get().getViewOrder() + 1;
            comment.setParentUid(null);
            comment.setViewOrder(viewOrder);
            comment.setDepth(1);
        }

        commentRepository.save(comment);
    }

    @Override
    public void clientUpdate(String uid, CommentDto.Update updateDto, SinghaUser authUser) {
        Comment comment = commentRepository.findById(uid).orElseThrow(() -> new CommentNotFoundException());
        if (!comment.getUserUid().equals(authUser.getUser().getUid())) {
            boolean isAdmin = authUser.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
            if (!isAdmin) throw new PostAccessDenyException();
        }
        String keepWriter = comment.getWriter();
        comment = CommentMapper.INSTANCE.updateDtoToEntity(updateDto, comment);
        comment.setWriter(keepWriter); // 수정으로 작성자명을 바꿀 수 없다
        commentRepository.save(comment);
    }

    @Override
    public void clientDelete(String uid, SinghaUser authUser) {
        Comment comment = commentRepository.findById(uid).orElseThrow(() -> new CommentNotFoundException());
        if (!comment.getUserUid().equals(authUser.getUser().getUid())) {
            boolean isAdmin = authUser.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
            if (!isAdmin) throw new PostAccessDenyException();
        }
        commentRepository.delete(comment);
    }

    private boolean isTeamMember(String teamUid, String userUid) {
        com.ttwijang.cms.entity.Team team = teamRepository.findByUid(teamUid).orElse(null);
        if (team == null) return false;
        if (userUid.equals(team.getOwnerUid())) return true;
        return teamMemberRepository.findByTeamUidAndUserUid(teamUid, userUid)
                .map(m -> m.getStatus() == com.ttwijang.cms.entity.TeamMember.MemberStatus.APPROVED
                        || m.getStatus() == com.ttwijang.cms.entity.TeamMember.MemberStatus.LEAVE_PENDING)
                .orElse(false);
    }
}
