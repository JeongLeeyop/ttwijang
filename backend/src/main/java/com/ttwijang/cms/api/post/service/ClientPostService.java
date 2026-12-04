package com.ttwijang.cms.api.post.service;

import java.util.List;
import java.util.Optional;

import javax.transaction.Transactional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import com.ttwijang.cms.api.board.exception.BoardNotFoundException;
import com.ttwijang.cms.api.board.repository.BoardRepository;
import com.ttwijang.cms.api.post.dto.PostDataDto;
import com.ttwijang.cms.api.post.dto.PostDto;
import com.ttwijang.cms.api.post.dto.mapper.PostMapper;
import com.ttwijang.cms.api.post.dto.search.PostSearch;
import com.ttwijang.cms.api.post.exception.PostAccessDenyException;
import com.ttwijang.cms.api.post.exception.PostNotFoundException;
import com.ttwijang.cms.api.post.exception.PostNotValidException;
import com.ttwijang.cms.api.post.exception.PostSearchNotValidExcpetion;
import com.ttwijang.cms.api.post.repository.PostLikeRepository;
import com.ttwijang.cms.api.post.repository.PostRepository;
import com.ttwijang.cms.api.post.repository.query.PostQuery;
import com.ttwijang.cms.api.user.repository.UserRepository;
import com.ttwijang.cms.api.user.service.ClientUserService;
import com.ttwijang.cms.entity.Board;
import com.ttwijang.cms.entity.BoardField;
import com.ttwijang.cms.entity.Post;
import com.ttwijang.cms.entity.PostLike;
import com.ttwijang.cms.oauth.SinghaUser;

import lombok.AllArgsConstructor;

public interface ClientPostService {
	Page<PostDto.ClientList> list(PostSearch search, Pageable pageable, SinghaUser authUser);
	PostDto.ClientDetail detail(String uid, SinghaUser authUser);
	PostDto.ClientDetail addViewCount(String uid, SinghaUser authUser);
	PostDto.ClientDetail add(PostDto.Add addDto, SinghaUser authUser);
	PostDto.ClientDetail update(Post post, PostDto.Update postUpdateDto, SinghaUser authUser);
	void delete(String uid, SinghaUser authUser);
}

@Service
@AllArgsConstructor
class ClientPostServiceImpl implements ClientPostService {
    private final PostRepository postRepository;
    private final BoardRepository boardRepository;
    private final ClientUserService clientUserService;
	private final UserRepository userRepository;
	private final PostLikeRepository postLikeRepository;
	private final PostQuery postQuery;
	private final com.ttwijang.cms.api.team.repository.TeamRepository teamRepository;
	private final com.ttwijang.cms.api.team.repository.TeamMemberRepository teamMemberRepository;

	@Override
	public Page<PostDto.ClientList> list(PostSearch search, Pageable pageable, SinghaUser authUser) {
		// 팀 커뮤니티 게시글 조회 (teamUid 기반)
		if (StringUtils.hasText(search.getTeamUid())) {
			int page = pageable.getPageNumber();
			int size = pageable.getPageSize();
			PageRequest pageRequest = PageRequest.of(page, size, Sort.by(Direction.DESC, "createDate"));
			if (StringUtils.hasText(search.getSort()) && search.getSort().equals("hot")) {
				pageRequest = PageRequest.of(page, size, Sort.by(Sort.Order.desc("likeCount"), Sort.Order.asc("createDate")));
			}
			search.setAdminStatus(false);
			if (authUser != null) {
				if (authUser.getAuthorities().stream().anyMatch(authority -> authority.getAuthority().equals("ROLE_ADMIN"))) {
					search.setAdminStatus(true);
				}
			}
			List<PostDto.ClientList> list = postQuery.list(search, pageRequest, authUser);
			int count = postQuery.getTotalCount(search, pageRequest, authUser);
			return new PageImpl<>(list, pageRequest, count);
		}

		// 기존 게시판 기반 조회
		if (!StringUtils.hasText(search.getBoardUid())) throw new PostSearchNotValidExcpetion("게시판고유값을 입력하세요.");
		Board board = boardRepository.findById(search.getBoardUid()).orElseThrow(() -> new BoardNotFoundException());
		authCheck(board, authUser, "READ");

		int page = pageable.getPageNumber();
		int size = pageable.getPageSize();
		PageRequest pageRequest = PageRequest.of(page, size, Sort.by(Direction.DESC, "createDate"));

		if (board.isNoticeState()) pageRequest = PageRequest.of(page, size, Sort.by(Sort.Order.desc("noticeState"), Sort.Order.asc("createDate")));
		if (board.isReplyState()) pageRequest = PageRequest.of(page, size, Sort.by(Sort.Order.desc("viewOrder"), Sort.Order.asc("createDate")));
		if (StringUtils.hasText(search.getSort()) && search.getSort().equals("hot")) {
			pageRequest = PageRequest.of(page, size, Sort.by(Sort.Order.desc("likeCount"), Sort.Order.asc("createDate")));
		}

		search.setAdminStatus(false);
		if (authUser != null) {
			if (authUser.getAuthorities().stream().anyMatch(authority -> authority.getAuthority().equals("ROLE_ADMIN"))) {
				search.setAdminStatus(true);
			}
		}

		if (board.isSecretState()) {
			search.setSecretBoard(true);
			if (authUser != null) {
				search.setUserUid(authUser.getUser().getUid()); 
				if (authUser.getAuthorities().stream().anyMatch(authority -> authority.getAuthority().equals("ROLE_ADMIN"))) {
					search.setSecretBoard(false);
				}
			}
		}
		List<PostDto.ClientList> list = postQuery.list(search, pageRequest, authUser);
		int count = postQuery.getTotalCount(search, pageRequest, authUser);
		return new PageImpl<>(list, pageRequest, count);
	}

	@Override
	public PostDto.ClientDetail detail(String uid, SinghaUser authUser) {
		Optional<Post> optional = postRepository.findById(uid);
		optional.orElseThrow(() -> new PostNotFoundException());
		Post post = optional.get();
		Board board = boardRepository.findById(post.getBoardUid()).orElseThrow(() -> new BoardNotFoundException());
		authCheck(board, authUser, "READ");

		if (board.isSecretState()) postAuthCheck(post, authUser);

		return PostMapper.INSTANCE.entityToClientDetail(post);
	}

	@Override
	@Transactional
	public PostDto.ClientDetail addViewCount(String uid, SinghaUser authUser) {
		Post post = postRepository.findById(uid).orElseThrow(() -> new PostNotFoundException());

		// 팀 커뮤니티 게시글은 게시판 권한 체크 스킵
		if (!StringUtils.hasText(post.getTeamUid())) {
			Board board = boardRepository.findById(post.getBoardUid()).orElseThrow(() -> new BoardNotFoundException());
			authCheck(board, authUser, "READ");
			if (board.isSecretState()) postAuthCheck(post, authUser);
		}

		int viewCount = post.getViewCount();
		post.setViewCount(viewCount + 1);
		Post updatedPost = postRepository.save(post);

		PostDto.ClientDetail postDetail = PostMapper.INSTANCE.entityToClientDetail(updatedPost);
		if (authUser != null) {
			Optional<PostLike> optional = postLikeRepository.findByPostUidAndUserUid(uid, authUser.getUser().getUid());
			postDetail.setLikeStatus(optional.isPresent());
			if (updatedPost.getUserUid() != null) {
				if (updatedPost.getUserUid().equals(authUser.getUser().getUid())) postDetail.setHasAuthority(true);
				if (authUser.getAuthorities().stream().anyMatch(predicate -> predicate.getAuthority().equals("ROLE_ADMIN"))) {
					postDetail.setHasAuthority(true);
				}
			}
		}
		
		return postDetail;
	}

	@Transactional
	@Override
	public PostDto.ClientDetail add(PostDto.Add addDto, SinghaUser authUser) {
		Post post = PostMapper.INSTANCE.addDtoToEntity(addDto);

		if (authUser != null) {
			post.setUserUid(authUser.getUser().getUid());
		}

		// 팀 커뮤니티 게시글 (boardUid 없이 teamUid로 작성)
		if (StringUtils.hasText(addDto.getTeamUid()) && !StringUtils.hasText(addDto.getBoardUid())) {
			if (authUser == null) throw new PostAccessDenyException();
			// 그 팀 소속(운영자·APPROVED·탈퇴 신청 중)만 작성, 공지는 운영자·매니저만, 작성자명은 실명 고정(2026-12-04).
			// 예전엔 로그인만 하면 아무 팀 게시판에 쓸 수 있었고, 공지 지정·작성자명(writer)도 마음대로 보낼 수 있었다.
			String role = teamRole(addDto.getTeamUid(), authUser.getUser().getUid());
			if (role == null) throw new PostAccessDenyException();
			if (!"OWNER".equals(role) && !"MANAGER".equals(role)) post.setNoticeStatus(false);
			post.setWriter(authUser.getUser().getActualName());
			post.setTeamUid(addDto.getTeamUid());
			post.setParentUid(null);

			int viewOrder = 0;
			Optional<Post> optional = postRepository.findTopByOrderByViewOrderDesc();
			if (optional.isPresent()) viewOrder = optional.get().getViewOrder() + 1;
			post.setViewOrder(viewOrder);
			post.setDepth(1);

			if (!StringUtils.hasText(addDto.getWriter()) && authUser.getUser().getActualName() != null) {
				post.setWriter(authUser.getUser().getActualName());
			}

			return PostMapper.INSTANCE.entityToClientDetail(postRepository.save(post));
		}

		// 기존 게시판 기반 게시글 작성
		Board board = boardRepository.findById(post.getBoardUid()).orElseThrow(() -> new BoardNotFoundException());

		if (StringUtils.hasText(addDto.getParentUid())) {
			authCheck(board, authUser, "REPLY");
		} else {
			authCheck(board, authUser, "WRITE");
			post.setParentUid(null);
		}
		validate(board.getFieldList(), addDto.getDataList());

		int viewOrder = 0;
		Optional<Post> optional = postRepository.findTopByOrderByViewOrderDesc();
		if (optional.isPresent()) viewOrder = optional.get().getViewOrder() + 1;
		post.setViewOrder(viewOrder);
		post.setDepth(1);

		if (StringUtils.hasText(addDto.getParentUid())) {
			postRepository.findById(addDto.getParentUid()).ifPresent(parent -> {
				post.setViewOrder(parent.getViewOrder());
				post.setDepth(parent.getDepth() + 1);
			});
		}

		if (!StringUtils.hasText(addDto.getWriter()) && authUser.getUser().getActualName() != null) {
			post.setWriter(authUser.getUser().getActualName());
		}

		return PostMapper.INSTANCE.entityToClientDetail(postRepository.save(post));
	}

	@Transactional
	@Override
	public PostDto.ClientDetail update(Post post, PostDto.Update postUpdateDto, SinghaUser authUser) {
		if (StringUtils.hasText(post.getBoardUid())) {
			Board board = boardRepository.findById(post.getBoardUid()).orElseThrow(() -> new BoardNotFoundException());
			authCheck(board, authUser, "WRITE");
			validate(board.getFieldList(), postUpdateDto.getDataList());
		}
		postAuthCheck(post, authUser);
		// Post updatedPost = update(post, postUpdateDto);

		boolean keepNotice = post.isNoticeStatus();
		String keepWriter = post.getWriter();
        post = PostMapper.INSTANCE.updateDtoToEntity(postUpdateDto, post);
		// 팀 게시글: 공지 지정은 운영자·매니저만, 작성자명 변경 불가(2026-12-04)
		if (StringUtils.hasText(post.getTeamUid())) {
			String role = teamRole(post.getTeamUid(), authUser.getUser().getUid());
			if (!"OWNER".equals(role) && !"MANAGER".equals(role)) post.setNoticeStatus(keepNotice);
			post.setWriter(keepWriter);
		}
		post = postRepository.save(post);
		return PostMapper.INSTANCE.entityToClientDetail(post);
	}

	@Transactional
	@Override
	public void delete(String uid, SinghaUser authUser) {
		Optional<Post> optional = postRepository.findById(uid);
		optional.orElseThrow(() -> new PostNotFoundException());
		Post post = optional.get();

		if (StringUtils.hasText(post.getBoardUid())) {
			Board board = boardRepository.findById(post.getBoardUid()).orElseThrow(() -> new BoardNotFoundException());
			authCheck(board, authUser, "DELETE");
		}
		postAuthCheck(post, authUser);
        /*
		post.getFileList().forEach(file -> attachedFileService.changeState(file.getFile().getUid(), false));
		postFileRepository.deleteByPostFilePkPostUid(post.getUid());
        */
		// postRepository.delete(post);

		post.setDeleteStatus(true);
		postRepository.save(post);
		
		Optional<List<Post>> postList = postRepository.findAllByParentUid(uid);
		if(postList.isPresent()){
			List<Post> itemList = postList.get();
			for (Post item  : itemList) {
				item.setDeleteStatus(true);
				postRepository.save(item);
			}
		}

	}

    public void validate(List<BoardField> boardFieldList, List<PostDataDto.Save> postDataList) {
		if (boardFieldList.size() != postDataList.size()) throw new PostNotValidException("게시글 데이터 개수가 게시판 필드 개수와 일치하지 않습니다.");
		int index = 0;
		for (BoardField boardField : boardFieldList) {
			PostDataDto.Save postData = postDataList.get(index);
			if (boardField.isRequiredState() && !StringUtils.hasText(postData.getInputValue()))
				throw new PostNotValidException(boardField.getFieldName() + "은(는) 필수 입력 항목입니다.");
			if (boardField.getInputLimit() < postData.getInputValue().length()
					&& !boardField.getFieldType().getTypeCode().equals("FILE")
					&& !boardField.getFieldType().getTypeCode().equals("PHOTO")) {
				throw new PostNotValidException(boardField.getFieldName() + "은(는) 최대 " + boardField.getInputLimit() + "자 입니다.");
			}
			index++;
		}
	}

	public void authCheck(Board board, SinghaUser authUser, String type) {
		String boardAuth = board.getAuthWrite().toString();
		switch (type) {
			case "READ":
				boardAuth = board.getAuthRead().toString();
				break;
			case "REPLY":
				boardAuth = board.getAuthReply().toString();
				break;
			default:
				break;
		}
		if (boardAuth.equals("GUEST"))
			return;
		if (boardAuth.equals("MEMBER")) {
			if (authUser == null) throw new PostAccessDenyException();
			/*
			int index = 0;
			for (BoardRole boardRole : board.getRoleList()) {
				for (GrantedAuthority role : userDetail.getAuthorities()) {
					if (role.getAuthority().equals("ROLE_ADMIN")) index++;
					if (boardRole.getAction().equals(type) && role.getAuthority().equals(boardRole.getRoleCode())) index++;
				}
			}
			if (index == 0) throw new PostAccessDenyException();
			*/
		}
		if (boardAuth.equals("MANAGER")) {
			if (authUser == null) throw new PostAccessDenyException();
			if (!authUser.getAuthorities().stream().anyMatch(predicate -> predicate.getAuthority().equals("ROLE_ADMIN"))) {
				throw new PostAccessDenyException();
			}
		}
	}

	/** 팀 안에서의 역할 — 운영자면 OWNER, 소속(APPROVED·LEAVE_PENDING)이면 그 역할, 아니면 null */
	private String teamRole(String teamUid, String userUid) {
		com.ttwijang.cms.entity.Team team = teamRepository.findByUid(teamUid).orElse(null);
		if (team == null || team.getStatus() == com.ttwijang.cms.entity.Team.TeamStatus.DELETED) return null;
		if (userUid.equals(team.getOwnerUid())) return "OWNER";
		return teamMemberRepository.findByTeamUidAndUserUid(teamUid, userUid)
				.filter(m -> m.getStatus() == com.ttwijang.cms.entity.TeamMember.MemberStatus.APPROVED
						|| m.getStatus() == com.ttwijang.cms.entity.TeamMember.MemberStatus.LEAVE_PENDING)
				.map(m -> m.getRole().name())
				.orElse(null);
	}

	public void postAuthCheck(Post post, SinghaUser authUser) {
		if (authUser != null) {
			boolean hasAuth = false;
			if (!authUser.getAuthorities().stream().anyMatch(predicate -> predicate.getAuthority().equals("ROLE_ADMIN"))) {
				if (post.getUserUid().equals(authUser.getUser().getUid())) {
					hasAuth = true;
				}
				if (post.getOwnerUid() != null && post.getOwnerUid().equals(authUser.getUser().getUid())) {
					hasAuth = true;
				}
			} else {
				hasAuth = true;
			}
			if (!hasAuth) throw new PostAccessDenyException();
		} else {
			throw new PostAccessDenyException();
		}
	}
}
