package com.ttwijang.cms.api.participant.service;

import java.time.LocalDate;
import java.time.Period;
import java.util.HashSet;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ttwijang.cms.api.guest.repository.GuestApplicationRepository;
import com.ttwijang.cms.api.guest.repository.GuestRecruitmentRepository;
import com.ttwijang.cms.api.league.repository.LeagueMatchApplicationRepository;
import com.ttwijang.cms.api.league.repository.LeagueMatchRepository;
import com.ttwijang.cms.api.match.repository.FutsalMatchRepository;
import com.ttwijang.cms.api.match.repository.MatchApplicationRepository;
import com.ttwijang.cms.api.participant.dto.ParticipantContactDto;
import com.ttwijang.cms.api.team.repository.TeamMemberRepository;
import com.ttwijang.cms.api.team.repository.TeamRepository;
import com.ttwijang.cms.api.user.repository.UserRepository;
import com.ttwijang.cms.entity.FutsalMatch;
import com.ttwijang.cms.entity.GuestApplication;
import com.ttwijang.cms.entity.GuestRecruitment;
import com.ttwijang.cms.entity.LeagueMatch;
import com.ttwijang.cms.entity.LeagueMatchApplication;
import com.ttwijang.cms.entity.MatchApplication;
import com.ttwijang.cms.entity.Team;
import com.ttwijang.cms.entity.TeamMember;
import com.ttwijang.cms.entity.User;

import lombok.RequiredArgsConstructor;

/**
 * 경기 참여자 연락처 조회 (2026-12-10).
 * 그 경기를 운영하는 팀의 운영자·매니저만, 그 경기에 실제로 참여(APPROVED)한 사람의 연락처만 볼 수 있다.
 * - GUEST : 모집 팀 운영진 → 게스트 신청자 + 연결된 매치의 신청자
 * - MATCH : 주최 팀 운영진 → 매치 신청자 + 연결된 게스트 모집의 게스트
 * - LEAGUE: 홈·원정 팀 운영진 → 자기 팀 소속 참가 신청자만(상대 팀 선수 연락처는 제공하지 않음)
 * 근거: 회원가입 "개인정보 제3자 제공 동의" + 신청 확인창 안내(신청하면 운영 팀에 연락처가 제공됨).
 */
@Service
@RequiredArgsConstructor
public class ParticipantContactService {

    private final GuestRecruitmentRepository guestRecruitmentRepository;
    private final GuestApplicationRepository guestApplicationRepository;
    private final FutsalMatchRepository futsalMatchRepository;
    private final MatchApplicationRepository matchApplicationRepository;
    private final LeagueMatchRepository leagueMatchRepository;
    private final LeagueMatchApplicationRepository leagueMatchApplicationRepository;
    private final TeamRepository teamRepository;
    private final TeamMemberRepository teamMemberRepository;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public ParticipantContactDto getContact(String type, String refUid, String targetUserUid, String requesterUid) {
        if (type == null || refUid == null || targetUserUid == null) {
            throw new IllegalArgumentException("조회할 참여자 정보가 올바르지 않습니다.");
        }
        switch (type.toUpperCase()) {
            case "GUEST":
                return guestContact(refUid, targetUserUid, requesterUid);
            case "MATCH":
                return matchContact(refUid, targetUserUid, requesterUid);
            case "LEAGUE":
                return leagueContact(refUid, targetUserUid, requesterUid);
            default:
                throw new IllegalArgumentException("조회할 참여자 정보가 올바르지 않습니다.");
        }
    }

    private ParticipantContactDto guestContact(String recruitmentUid, String target, String requester) {
        GuestRecruitment recruitment = guestRecruitmentRepository.findByUid(recruitmentUid)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 게스트 모집입니다."));
        requireManager(recruitment.getTeamUid(), requester);

        GuestApplication guest = guestApplicationRepository.findByRecruitmentUidAndUserUid(recruitmentUid, target)
                .filter(a -> a.getStatus() == GuestApplication.ApplicationStatus.APPROVED)
                .orElse(null);
        if (guest != null) {
            return build(target, "게스트", guest.getPosition());
        }
        if (recruitment.getMatchUid() != null) {
            MatchApplication app = approvedMatchApplication(recruitment.getMatchUid(), target);
            if (app != null) return build(target, teamName(app.getApplicantTeamUid()), null);
        }
        throw notParticipant();
    }

    private ParticipantContactDto matchContact(String matchUid, String target, String requester) {
        FutsalMatch match = futsalMatchRepository.findByUid(matchUid)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 매치입니다."));
        requireManager(match.getHostTeamUid(), requester);

        MatchApplication app = approvedMatchApplication(matchUid, target);
        if (app != null) return build(target, teamName(app.getApplicantTeamUid()), null);

        GuestRecruitment recruitment = guestRecruitmentRepository.findFirstByMatchUidOrderByCreatedDateDesc(matchUid)
                .orElse(null);
        if (recruitment != null) {
            GuestApplication guest = guestApplicationRepository
                    .findByRecruitmentUidAndUserUid(recruitment.getUid(), target)
                    .filter(a -> a.getStatus() == GuestApplication.ApplicationStatus.APPROVED)
                    .orElse(null);
            if (guest != null) return build(target, "게스트", guest.getPosition());
        }
        throw notParticipant();
    }

    private ParticipantContactDto leagueContact(String leagueMatchUid, String target, String requester) {
        LeagueMatch match = leagueMatchRepository.findByUid(leagueMatchUid)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 리그 경기입니다."));
        Set<String> managedTeams = new HashSet<>();
        if (isManager(match.getHomeTeamUid(), requester)) managedTeams.add(match.getHomeTeamUid());
        if (isManager(match.getAwayTeamUid(), requester)) managedTeams.add(match.getAwayTeamUid());
        if (managedTeams.isEmpty()) throw noPermission();

        LeagueMatchApplication app = leagueMatchApplicationRepository.findByLeagueMatchUidAndUserUid(leagueMatchUid, target)
                .filter(a -> a.getStatus() == LeagueMatchApplication.ApplicationStatus.APPROVED)
                .orElseThrow(this::notParticipant);
        if (!managedTeams.contains(app.getTeamUid())) {
            throw new IllegalArgumentException("상대 팀 선수의 연락처는 볼 수 없습니다.");
        }
        return build(target, teamName(app.getTeamUid()), null);
    }

    private MatchApplication approvedMatchApplication(String matchUid, String userUid) {
        return matchApplicationRepository.findByMatchUidAndStatus(matchUid, MatchApplication.ApplicationStatus.APPROVED)
                .stream()
                .filter(a -> userUid.equals(a.getApplicantUserUid()))
                .findFirst()
                .orElse(null);
    }

    private void requireManager(String teamUid, String requester) {
        if (!isManager(teamUid, requester)) throw noPermission();
    }

    /** 팀 운영자(ownerUid) 또는 APPROVED 상태의 OWNER·MANAGER 역할 팀원 */
    private boolean isManager(String teamUid, String userUid) {
        if (teamUid == null || userUid == null) return false;
        Team team = teamRepository.findByUid(teamUid).orElse(null);
        if (team == null) return false;
        if (userUid.equals(team.getOwnerUid())) return true;
        return teamMemberRepository.findByTeamUidAndUserUid(teamUid, userUid)
                .filter(m -> m.getStatus() == TeamMember.MemberStatus.APPROVED)
                .map(m -> m.getRole() == TeamMember.MemberRole.OWNER || m.getRole() == TeamMember.MemberRole.MANAGER)
                .orElse(false);
    }

    private String teamName(String teamUid) {
        if (teamUid == null) return "";
        return teamRepository.findByUid(teamUid).map(Team::getName).orElse("");
    }

    private ParticipantContactDto build(String userUid, String role, String position) {
        User user = userRepository.findByUid(userUid).orElseThrow(this::notParticipant);
        Integer age = null;
        LocalDate birth = user.getBirth();
        if (birth != null) {
            int years = Period.between(birth, LocalDate.now()).getYears();
            if (years > 0 && years < 120) age = years; // 잘못 입력된 생년월일(미래 날짜 등)은 숨김
        }
        return ParticipantContactDto.builder()
                .uid(user.getUid())
                .name(user.getActualName())
                .phone(user.getConcatNumber())
                .gender(user.getGender())
                .age(age)
                .role(role)
                .position(position)
                .profileImageUrl(user.getProfileImageUrl())
                .build();
    }

    private IllegalArgumentException noPermission() {
        return new IllegalArgumentException("이 경기를 운영하는 팀의 운영자만 참여자 연락처를 볼 수 있습니다.");
    }

    private IllegalArgumentException notParticipant() {
        return new IllegalArgumentException("이 경기의 참여자가 아닙니다.");
    }
}
