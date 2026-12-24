package com.ttwijang.cms.api.league.service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.Period;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ttwijang.cms.api.cash.dto.CashDto;
import com.ttwijang.cms.api.cash.service.CashService;
import com.ttwijang.cms.api.league.dto.LeagueDto;
import com.ttwijang.cms.api.league.repository.LeagueMatchApplicationRepository;
import com.ttwijang.cms.api.league.repository.LeagueMatchRepository;
import com.ttwijang.cms.api.league.repository.LeagueMatchScoreSubmissionRepository;
import com.ttwijang.cms.api.league.repository.LeagueRepository;
import com.ttwijang.cms.api.league.repository.LeagueTeamRepository;
import com.ttwijang.cms.api.manner.repository.MannerRatingRepository;
import com.ttwijang.cms.api.match.repository.MatchConfigRepository;
import com.ttwijang.cms.api.notification.service.NotificationService;
import com.ttwijang.cms.api.team.repository.TeamMemberRepository;
import com.ttwijang.cms.api.team.repository.TeamRepository;
import com.ttwijang.cms.api.user.repository.UserRepository;
import com.ttwijang.cms.entity.League;
import com.ttwijang.cms.entity.LeagueMatch;
import com.ttwijang.cms.entity.LeagueMatchApplication;
import com.ttwijang.cms.entity.LeagueMatchScoreSubmission;
import com.ttwijang.cms.entity.LeagueTeam;
import com.ttwijang.cms.entity.MannerRating;
import com.ttwijang.cms.entity.MatchConfig;
import com.ttwijang.cms.entity.Notification;
import com.ttwijang.cms.entity.Team;
import com.ttwijang.cms.entity.TeamMember;
import com.ttwijang.cms.entity.User;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class LeagueService {

    private final LeagueRepository leagueRepository;
    private final LeagueTeamRepository leagueTeamRepository;
    private final LeagueMatchRepository leagueMatchRepository;
    private final LeagueMatchApplicationRepository leagueMatchApplicationRepository;
    private final LeagueMatchScoreSubmissionRepository leagueMatchScoreSubmissionRepository;
    private final TeamRepository teamRepository;
    private final TeamMemberRepository teamMemberRepository;
    private final UserRepository userRepository;
    private final MannerRatingRepository mannerRatingRepository;
    private final MatchConfigRepository matchConfigRepository;
    private final CashService cashService;
    private final NotificationService notificationService;

    /**
     * 리그 목록 조회
     * BR-04: 지역별 리그 전환 지원 (시/군/구 포함)
     */
    @Transactional(readOnly = true)
    public Page<LeagueDto.ListResponse> getLeagueList(String regionSido, String regionSigungu, 
            League.LeagueStatus status, Pageable pageable) {
        Page<League> leagues;
        if (regionSido != null && !regionSido.isEmpty()) {
            leagues = leagueRepository.findByRegionAndStatus(regionSido, regionSigungu, status, pageable);
        } else if (regionSigungu != null && !regionSigungu.isEmpty()) {
            // regionCode로 조회 시: 도 필터 없이 시/군/구 이름으로만 조회
            leagues = leagueRepository.findBySigunguAndStatus(regionSigungu, status, pageable);
        } else if (status != null) {
            leagues = leagueRepository.findByStatus(status, pageable);
        } else {
            leagues = leagueRepository.findAll(pageable);
        }
        return leagues.map(this::toListResponse);
    }

    /**
     * 리그 상세 조회
     */
    @Transactional(readOnly = true)
    public LeagueDto.DetailResponse getLeagueDetail(String uid) {
        League league = leagueRepository.findByUid(uid)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 리그입니다."));

        List<LeagueDto.LeagueStandingResponse> standings = getLeagueStandings(uid);
        List<LeagueDto.MatchResponse> upcomingMatches = getUpcomingMatches(uid, 5);
        List<LeagueDto.MatchResponse> recentResults = getRecentResults(uid, 5);

        return LeagueDto.DetailResponse.builder()
                .uid(league.getUid())
                .name(league.getName())
                .description(league.getDescription())
                .season(league.getSeason())
                .startDate(league.getStartDate())
                .endDate(league.getEndDate())
                .regionSido(league.getRegionSido())
                .regionSigungu(league.getRegionSigungu())
                .currentTeams(league.getCurrentTeams())
                .maxTeams(league.getMaxTeams())
                .status(league.getStatus())
                .rules(league.getRules())
                .introContent(league.getIntroContent())
                .participationPoints(league.getParticipationPoints())
                .standings(standings)
                .upcomingMatches(upcomingMatches)
                .recentResults(recentResults)
                .build();
    }

    /**
     * 리그 월별 순위표 조회 — 해당 월에 완료된 경기만으로 승/무/패/승점/득실차 집계.
     * (전체 누적 순위표(getLeagueStandings)와 달리 LeagueTeam의 누적 필드를 쓰지 않고
     *  그 달의 LeagueMatch 기록에서 직접 재계산함)
     */
    @Transactional(readOnly = true)
    public List<LeagueDto.LeagueStandingResponse> getLeagueStandingsByMonth(String leagueUid, int year, int month) {
        LocalDate startDate = LocalDate.of(year, month, 1);
        LocalDate endDate = startDate.plusMonths(1).minusDays(1);

        List<LeagueMatch> matches = leagueMatchRepository
                .findByLeagueUidAndMatchDateBetween(leagueUid, startDate, endDate)
                .stream()
                .filter(m -> m.getStatus() == LeagueMatch.MatchStatus.COMPLETED)
                .collect(Collectors.toList());

        // teamUid -> [played, wins, draws, losses, goalsFor, goalsAgainst, points]
        Map<String, int[]> stats = new HashMap<>();
        for (LeagueMatch m : matches) {
            int homeScore = m.getHomeScore() != null ? m.getHomeScore() : 0;
            int awayScore = m.getAwayScore() != null ? m.getAwayScore() : 0;
            int[] home = stats.computeIfAbsent(m.getHomeTeamUid(), k -> new int[7]);
            int[] away = stats.computeIfAbsent(m.getAwayTeamUid(), k -> new int[7]);

            home[0]++;
            away[0]++;
            home[4] += homeScore;
            home[5] += awayScore;
            away[4] += awayScore;
            away[5] += homeScore;

            if (homeScore > awayScore) {
                home[1]++;
                home[6] += 3;
                away[3]++;
            } else if (homeScore < awayScore) {
                away[1]++;
                away[6] += 3;
                home[3]++;
            } else {
                home[2]++;
                home[6] += 1;
                away[2]++;
                away[6] += 1;
            }
        }

        List<LeagueTeam> leagueTeams = leagueTeamRepository.findByLeagueUidOrderByRanking(leagueUid);
        List<LeagueDto.LeagueStandingResponse> monthlyStandings = new ArrayList<>();
        for (LeagueTeam lt : leagueTeams) {
            Team team = teamRepository.findByUid(lt.getTeamUid()).orElse(null);
            if (team == null) continue;
            boolean deleted = team.getStatus() == Team.TeamStatus.DELETED;
            if (lt.isWithdrawn() && !deleted) continue;

            int[] s = stats.getOrDefault(lt.getTeamUid(), new int[7]);
            monthlyStandings.add(LeagueDto.LeagueStandingResponse.builder()
                    .teamUid(team.getUid())
                    .teamCode(team.getTeamCode())
                    .teamName(team.getName())
                    .teamLogoUrl(team.getLogoFileUid())
                    .played(s[0])
                    .wins(s[1])
                    .draws(s[2])
                    .losses(s[3])
                    .goalsFor(s[4])
                    .goalsAgainst(s[5])
                    .goalDifference(s[4] - s[5])
                    .points(s[6])
                    .mannerScore(lt.getMannerScore())
                    .deleted(deleted)
                    .build());
        }

        monthlyStandings.sort(Comparator
                .comparingInt(LeagueDto.LeagueStandingResponse::getPoints).reversed()
                .thenComparing(Comparator.comparingInt(LeagueDto.LeagueStandingResponse::getGoalDifference).reversed()));

        int monthlyRanking = 1;
        for (LeagueDto.LeagueStandingResponse r : monthlyStandings) {
            r.setRanking(monthlyRanking++);
        }

        return monthlyStandings;
    }

    /**
     * 리그 순위표 조회
     */
    @Transactional(readOnly = true)
    public List<LeagueDto.LeagueStandingResponse> getLeagueStandings(String leagueUid) {
        List<LeagueTeam> leagueTeams = leagueTeamRepository.findByLeagueUidOrderByRanking(leagueUid);
        List<LeagueDto.LeagueStandingResponse> standings = new ArrayList<>();

        int ranking = 1;
        for (LeagueTeam lt : leagueTeams) {
            Team team = teamRepository.findByUid(lt.getTeamUid()).orElse(null);
            if (team == null) continue;
            boolean deleted = team.getStatus() == Team.TeamStatus.DELETED;
            // withdrawn(리그 탈퇴) 팀은 순위표에서 제외하되, 팀 삭제로 인한 자동 탈퇴는 예외적으로 노출
            if (lt.isWithdrawn() && !deleted) continue;
            standings.add(LeagueDto.LeagueStandingResponse.builder()
                    .ranking(ranking++)
                    .teamUid(team.getUid())
                    .teamCode(team.getTeamCode())
                    .teamName(team.getName())
                    .teamLogoUrl(team.getLogoFileUid())
                    .played(lt.getPlayed())
                    .wins(lt.getWins())
                    .draws(lt.getDraws())
                    .losses(lt.getLosses())
                    .goalsFor(lt.getGoalsFor())
                    .goalsAgainst(lt.getGoalsAgainst())
                    .goalDifference(lt.getGoalDifference())
                    .points(lt.getPoints())
                    .mannerScore(lt.getMannerScore())
                    .deleted(deleted)
                    .build());
        }
        return standings;
    }

    /**
     * 리그 일정 조회 (월별)
     */
    @Transactional(readOnly = true)
    public List<LeagueDto.MatchResponse> getLeagueSchedule(String leagueUid, Integer year, Integer month) {
        // year/month가 없으면 현재 월 기준
        LocalDate now = LocalDate.now();
        int targetYear = year != null ? year : now.getYear();
        int targetMonth = month != null ? month : now.getMonthValue();
        
        LocalDate startDate = LocalDate.of(targetYear, targetMonth, 1);
        LocalDate endDate = startDate.plusMonths(1).minusDays(1);
        
        List<LeagueMatch> matches = leagueMatchRepository.findByLeagueUidAndMatchDateBetween(
                leagueUid, startDate, endDate);

        List<LeagueMatch> sorted = matches.stream()
                .sorted(Comparator.comparing(LeagueMatch::getMatchDate, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(LeagueMatch::getMatchTime, Comparator.nullsLast(Comparator.naturalOrder())))
                .collect(Collectors.toList());
        return toMatchResponses(sorted, null);
    }

    /**
     * [관리자] 리그 전체 경기 목록 조회 (날짜 제한 없음)
     */
    @Transactional(readOnly = true)
    public List<LeagueDto.MatchResponse> getAllLeagueMatches(String leagueUid) {
        return getAllLeagueMatches(leagueUid, null);
    }

    /**
     * 리그 전체 경기 목록 조회 (사용자 컨텍스트 포함)
     */
    @Transactional(readOnly = true)
    public List<LeagueDto.MatchResponse> getAllLeagueMatches(String leagueUid, String currentUserUid) {
        List<LeagueMatch> sorted = leagueMatchRepository.findByLeagueUid(leagueUid).stream()
                .sorted(Comparator.comparing(LeagueMatch::getMatchDate, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(LeagueMatch::getMatchTime, Comparator.nullsLast(Comparator.naturalOrder())))
                .collect(Collectors.toList());
        return toMatchResponses(sorted, currentUserUid);
    }

    /**
     * 다가오는 경기 조회 (DB 레벨에서 SCHEDULED 필터링)
     */
    @Transactional(readOnly = true)
    public List<LeagueDto.MatchResponse> getUpcomingMatches(String leagueUid, int limit) {
        List<LeagueMatch> matches = leagueMatchRepository.findScheduledByLeagueUid(
                leagueUid, PageRequest.of(0, limit));

        return toMatchResponses(matches, null);
    }

    /**
     * 팀이 참가 중인 리그 목록 조회
     */
    @Transactional(readOnly = true)
    public List<LeagueDto.ListResponse> getLeaguesByTeam(String teamUid) {
        List<LeagueTeam> leagueTeams = leagueTeamRepository.findByTeamUid(teamUid);
        return leagueTeams.stream()
                .filter(lt -> !lt.isWithdrawn())
                .map(lt -> leagueRepository.findByUid(lt.getLeagueUid()).orElse(null))
                .filter(league -> league != null)
                .map(this::toListResponse)
                .collect(Collectors.toList());
    }

    /**
     * 최근 경기 결과 조회
     */
    @Transactional(readOnly = true)
    public List<LeagueDto.MatchResponse> getRecentResults(String leagueUid, int limit) {
        List<LeagueMatch> matches = leagueMatchRepository.findCompletedMatchesByLeagueUid(
                leagueUid, PageRequest.of(0, limit));

        return toMatchResponses(matches, null);
    }

    /**
     * 경기 결과 입력 (순위 자동 업데이트)
     * - 이미 COMPLETED 상태면 거부 (전적 중복 누적 방지)
     * - 점수 음수 입력 차단
     */
    @Transactional
    public LeagueDto.MatchResponse updateMatchResult(LeagueDto.MatchResultRequest request) {
        LeagueMatch match = leagueMatchRepository.findByUidForUpdate(request.getMatchUid())
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 경기입니다."));

        if (match.getStatus() == LeagueMatch.MatchStatus.CANCELLED) {
            throw new IllegalArgumentException("취소된 경기에는 결과를 입력할 수 없습니다.");
        }
        if (request.getHomeScore() < 0 || request.getAwayScore() < 0) {
            throw new IllegalArgumentException("점수는 0 이상이어야 합니다.");
        }

        boolean alreadyCompleted = match.getStatus() == LeagueMatch.MatchStatus.COMPLETED;
        if (alreadyCompleted) {
            // 기존 결과 역산 후 새 결과 적용
            reverseTeamStats(match);
        }

        match.setHomeScore(request.getHomeScore());
        match.setAwayScore(request.getAwayScore());
        match.setStatus(LeagueMatch.MatchStatus.COMPLETED);
        match = leagueMatchRepository.save(match);

        // 팀 전적 업데이트
        updateTeamStats(match);

        // 첫 완료 시 참가자에게 매너 평가 알림 발송
        if (!alreadyCompleted) {
            sendMannerRatingNotifications(match);
        }

        return toMatchResponse(match);
    }

    private void sendMannerRatingNotifications(LeagueMatch match) {
        List<LeagueMatchApplication> participants = leagueMatchApplicationRepository
                .findByLeagueMatchUidAndStatus(match.getUid(), LeagueMatchApplication.ApplicationStatus.APPROVED);

        String actionUrl = "/match-detail/" + match.getUid() + "?type=league&leagueUid=" + match.getLeagueUid();

        for (LeagueMatchApplication app : participants) {
            String opponentTeamUid = match.getHomeTeamUid().equals(app.getTeamUid())
                    ? match.getAwayTeamUid()
                    : match.getHomeTeamUid();
            Team opponentTeam = teamRepository.findByUid(opponentTeamUid).orElse(null);
            String opponentTeamName = opponentTeam != null ? opponentTeam.getName() : "상대팀";

            notificationService.createNotification(
                    app.getUserUid(),
                    Notification.NotificationType.LEAGUE,
                    "매너 점수를 입력해주세요",
                    "'" + opponentTeamName + "'과의 경기가 확정되었습니다. 상대팀 매너 점수를 기록해주세요.",
                    match.getUid(),
                    "LEAGUE_MATCH",
                    actionUrl
            );
        }
    }

    /**
     * 팀 전적 업데이트
     */
    private void updateTeamStats(LeagueMatch match) {
        LeagueTeam homeTeam = leagueTeamRepository.findByLeagueUidAndTeamUid(
                match.getLeagueUid(), match.getHomeTeamUid()).orElse(null);
        LeagueTeam awayTeam = leagueTeamRepository.findByLeagueUidAndTeamUid(
                match.getLeagueUid(), match.getAwayTeamUid()).orElse(null);

        if (homeTeam != null && awayTeam != null) {
            int homeScore = match.getHomeScore();
            int awayScore = match.getAwayScore();

            // 경기 수 증가
            homeTeam.setPlayed(homeTeam.getPlayed() + 1);
            awayTeam.setPlayed(awayTeam.getPlayed() + 1);

            // 득/실점 업데이트
            homeTeam.setGoalsFor(homeTeam.getGoalsFor() + homeScore);
            homeTeam.setGoalsAgainst(homeTeam.getGoalsAgainst() + awayScore);
            awayTeam.setGoalsFor(awayTeam.getGoalsFor() + awayScore);
            awayTeam.setGoalsAgainst(awayTeam.getGoalsAgainst() + homeScore);

            // 득실차 계산
            homeTeam.setGoalDifference(homeTeam.getGoalsFor() - homeTeam.getGoalsAgainst());
            awayTeam.setGoalDifference(awayTeam.getGoalsFor() - awayTeam.getGoalsAgainst());

            // 승/무/패 및 승점 계산
            if (homeScore > awayScore) {
                // 홈팀 승
                homeTeam.setWins(homeTeam.getWins() + 1);
                homeTeam.setPoints(homeTeam.getPoints() + 3);
                awayTeam.setLosses(awayTeam.getLosses() + 1);
            } else if (homeScore < awayScore) {
                // 원정팀 승
                awayTeam.setWins(awayTeam.getWins() + 1);
                awayTeam.setPoints(awayTeam.getPoints() + 3);
                homeTeam.setLosses(homeTeam.getLosses() + 1);
            } else {
                // 무승부
                homeTeam.setDraws(homeTeam.getDraws() + 1);
                homeTeam.setPoints(homeTeam.getPoints() + 1);
                awayTeam.setDraws(awayTeam.getDraws() + 1);
                awayTeam.setPoints(awayTeam.getPoints() + 1);
            }

            leagueTeamRepository.save(homeTeam);
            leagueTeamRepository.save(awayTeam);
        }
    }

    /**
     * 팀 전적 역산 (결과 수정 시 기존 결과 취소)
     */
    private void reverseTeamStats(LeagueMatch match) {
        LeagueTeam homeTeam = leagueTeamRepository.findByLeagueUidAndTeamUid(
                match.getLeagueUid(), match.getHomeTeamUid()).orElse(null);
        LeagueTeam awayTeam = leagueTeamRepository.findByLeagueUidAndTeamUid(
                match.getLeagueUid(), match.getAwayTeamUid()).orElse(null);

        if (homeTeam != null && awayTeam != null) {
            int homeScore = match.getHomeScore();
            int awayScore = match.getAwayScore();

            homeTeam.setPlayed(homeTeam.getPlayed() - 1);
            awayTeam.setPlayed(awayTeam.getPlayed() - 1);

            homeTeam.setGoalsFor(homeTeam.getGoalsFor() - homeScore);
            homeTeam.setGoalsAgainst(homeTeam.getGoalsAgainst() - awayScore);
            awayTeam.setGoalsFor(awayTeam.getGoalsFor() - awayScore);
            awayTeam.setGoalsAgainst(awayTeam.getGoalsAgainst() - homeScore);

            homeTeam.setGoalDifference(homeTeam.getGoalsFor() - homeTeam.getGoalsAgainst());
            awayTeam.setGoalDifference(awayTeam.getGoalsFor() - awayTeam.getGoalsAgainst());

            if (homeScore > awayScore) {
                homeTeam.setWins(homeTeam.getWins() - 1);
                homeTeam.setPoints(homeTeam.getPoints() - 3);
                awayTeam.setLosses(awayTeam.getLosses() - 1);
            } else if (homeScore < awayScore) {
                awayTeam.setWins(awayTeam.getWins() - 1);
                awayTeam.setPoints(awayTeam.getPoints() - 3);
                homeTeam.setLosses(homeTeam.getLosses() - 1);
            } else {
                homeTeam.setDraws(homeTeam.getDraws() - 1);
                homeTeam.setPoints(homeTeam.getPoints() - 1);
                awayTeam.setDraws(awayTeam.getDraws() - 1);
                awayTeam.setPoints(awayTeam.getPoints() - 1);
            }

            leagueTeamRepository.save(homeTeam);
            leagueTeamRepository.save(awayTeam);
        }
    }

    /**
     * BR-11: 리그 생성 (최고관리자 전용)
     */
    @Transactional
    public LeagueDto.DetailResponse createLeague(LeagueDto.CreateRequest request) {
        // 입력 검증(2026-12-04) — 시작일이 종료일보다 늦거나 음수 참가비·최대 팀 수가 그대로 저장됐다
        validateLeagueInput(request.getStartDate(), request.getEndDate(), request.getMaxTeams(), request.getParticipationPoints());
        League league = League.builder()
                .name(request.getName())
                .description(request.getDescription())
                .season(request.getSeason())
                .startDate(request.getStartDate())
                .endDate(request.getEndDate())
                .regionSido(request.getRegionSido())
                .regionSigungu(request.getRegionSigungu())
                .maxTeams(request.getMaxTeams())
                .currentTeams(0)
                .status(League.LeagueStatus.RECRUITING)
                .rules(request.getRules())
                .introContent(request.getIntroContent())
                .participationPoints(request.getParticipationPoints() != null ? request.getParticipationPoints() : 0)
                .bannerFileUid(request.getBannerFileUid())
                .build();

        league = leagueRepository.save(league);
        return getLeagueDetail(league.getUid());
    }

    /**
     * BR-11: 리그 수정 (최고관리자 전용)
     */
    @Transactional
    public LeagueDto.DetailResponse updateLeague(String uid, LeagueDto.UpdateRequest request) {
        // 리그 행 잠금 — 리그 참가(applyToLeague, 같은 잠금)와 엇갈려 참가비가 바뀐 채 결제되는 일 방지
        League league = leagueRepository.findByUidForUpdate(uid)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 리그입니다."));

        validateLeagueInput(
                request.getStartDate() != null ? request.getStartDate() : league.getStartDate(),
                request.getEndDate() != null ? request.getEndDate() : league.getEndDate(),
                request.getMaxTeams(), request.getParticipationPoints());
        long activeTeams = leagueTeamRepository.countByLeagueUidAndWithdrawnFalse(uid);
        if (request.getMaxTeams() != null && request.getMaxTeams() < activeTeams) {
            throw new IllegalArgumentException("최대 팀 수를 현재 참가 팀 수(" + activeTeams + "팀)보다 적게 바꿀 수 없습니다.");
        }
        // 이미 참가비를 낸 팀이 있으면 참가비 변경 불가 — 먼저 낸 팀과 나중에 낸 팀의 금액이 달라진다
        if (request.getParticipationPoints() != null
                && !request.getParticipationPoints().equals(league.getParticipationPoints())
                && activeTeams > 0) {
            throw new IllegalArgumentException("참가 팀이 있는 리그는 참가비를 바꿀 수 없습니다.");
        }

        if (request.getName() != null) league.setName(request.getName());
        if (request.getDescription() != null) league.setDescription(request.getDescription());
        if (request.getSeason() != null) league.setSeason(request.getSeason());
        if (request.getStartDate() != null) league.setStartDate(request.getStartDate());
        if (request.getEndDate() != null) league.setEndDate(request.getEndDate());
        if (request.getMaxTeams() != null) league.setMaxTeams(request.getMaxTeams());
        if (request.getStatus() != null) league.setStatus(request.getStatus());
        if (request.getRules() != null) league.setRules(request.getRules());
        if (request.getIntroContent() != null) league.setIntroContent(request.getIntroContent());
        if (request.getParticipationPoints() != null) league.setParticipationPoints(request.getParticipationPoints());
        if (request.getBannerFileUid() != null) league.setBannerFileUid(request.getBannerFileUid());

        league = leagueRepository.save(league);
        return getLeagueDetail(league.getUid());
    }

    private void validateLeagueInput(LocalDate start, LocalDate end, Integer maxTeams, Integer points) {
        if (start != null && end != null && start.isAfter(end)) {
            throw new IllegalArgumentException("리그 시작일이 종료일보다 늦을 수 없습니다.");
        }
        if (maxTeams != null && maxTeams < 2) {
            throw new IllegalArgumentException("최대 팀 수는 2팀 이상이어야 합니다.");
        }
        if (points != null && points < 0) {
            throw new IllegalArgumentException("참가비는 0 이상이어야 합니다.");
        }
    }

    /**
     * BR-11: 리그 삭제 (최고관리자 전용)
     * - 연관된 LeagueMatchApplication / LeagueMatch / LeagueTeam을 명시적으로 정리하여 고아 레코드 방지
     */
    @Transactional
    public void deleteLeague(String uid) {
        League league = leagueRepository.findByUid(uid)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 리그입니다."));

        // 1) 리그 매치 신청 내역 삭제
        List<LeagueMatch> matches = leagueMatchRepository.findByLeagueUid(uid);
        if (!matches.isEmpty()) {
            List<String> matchUids = matches.stream()
                    .map(LeagueMatch::getUid)
                    .collect(Collectors.toList());
            leagueMatchApplicationRepository.deleteByLeagueMatchUidIn(matchUids);
            // 점수 제출 내역도 같이 지운다 — 경기 단건 삭제(deleteLeagueMatch)와 달리 남아 고아 레코드가 됐다(2026-12-03)
            leagueMatchScoreSubmissionRepository.deleteByMatchUidIn(matchUids);
        }
        // 2) 리그 매치 삭제
        leagueMatchRepository.deleteAll(matches);
        // 3) 리그 참가 팀 삭제
        leagueTeamRepository.deleteAll(leagueTeamRepository.findByLeagueUid(uid));
        // 4) 리그 본체 삭제
        leagueRepository.delete(league);
    }

    /**
     * BR-12: 리그에 팀 추가 (최고관리자 전용)
     */
    @Transactional
    public LeagueDto.LeagueTeamResponse addTeamToLeague(String leagueUid, String teamUid) {
        League league = leagueRepository.findByUidForUpdate(leagueUid)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 리그입니다."));
        Team team = teamRepository.findByUid(teamUid)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 팀입니다."));

        // 이미 등록된 팀인지 확인 — 제거(withdrawn)된 팀은 다시 추가할 수 있게 복원한다(2026-12-03).
        // (league_team은 (leagueUid, teamUid) UNIQUE라 예전엔 한 번 제거한 팀을 영영 다시 넣을 수 없었다)
        LeagueTeam existing = leagueTeamRepository.findByLeagueUidAndTeamUid(leagueUid, teamUid).orElse(null);
        if (existing != null && !existing.isWithdrawn()) {
            throw new IllegalArgumentException("이미 리그에 등록된 팀입니다.");
        }
        if (team.getStatus() == Team.TeamStatus.DELETED) {
            throw new IllegalArgumentException("삭제된 팀은 리그에 추가할 수 없습니다.");
        }

        // 최대 팀 수 확인 — 실제 LeagueTeam 카운트 기준 (탈퇴/withdrawn 팀 제외)
        long actualCount = leagueTeamRepository.countByLeagueUidAndWithdrawnFalse(leagueUid);
        if (league.getMaxTeams() != null && actualCount >= league.getMaxTeams()) {
            throw new IllegalArgumentException("리그 최대 참가 팀 수를 초과했습니다.");
        }

        if (existing != null) {
            existing.setWithdrawn(false);
            leagueTeamRepository.save(existing);
            league.setCurrentTeams((league.getCurrentTeams() != null ? league.getCurrentTeams() : 0) + 1);
            leagueRepository.save(league);
            return LeagueDto.LeagueTeamResponse.builder()
                    .teamUid(team.getUid())
                    .teamName(team.getName())
                    .teamLogoUrl(team.getLogoFileUid())
                    .leagueName(league.getName())
                    .ranking(existing.getRanking())
                    .points(existing.getPoints())
                    .build();
        }

        LeagueTeam leagueTeam = LeagueTeam.builder()
                .leagueUid(leagueUid)
                .teamUid(teamUid)
                .ranking(0)
                .played(0)
                .wins(0)
                .draws(0)
                .losses(0)
                .goalsFor(0)
                .goalsAgainst(0)
                .goalDifference(0)
                .points(0)
                .mannerScore(0.0)
                .build();

        leagueTeamRepository.save(leagueTeam);

        // 참가 팀 수 업데이트
        league.setCurrentTeams((league.getCurrentTeams() != null ? league.getCurrentTeams() : 0) + 1);
        leagueRepository.save(league);

        return LeagueDto.LeagueTeamResponse.builder()
                .teamUid(team.getUid())
                .teamName(team.getName())
                .teamLogoUrl(team.getLogoFileUid())
                .leagueName(league.getName())
                .ranking(0)
                .points(0)
                .build();
    }

    /**
     * BR-12: 리그에서 팀 제거 (최고관리자 전용)
     */
    @Transactional
    public void removeTeamFromLeague(String leagueUid, String teamUid) {
        League league = leagueRepository.findByUidForUpdate(leagueUid)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 리그입니다."));

        LeagueTeam leagueTeam = leagueTeamRepository.findByLeagueUidAndTeamUid(leagueUid, teamUid)
                .orElseThrow(() -> new IllegalArgumentException("리그에 등록되지 않은 팀입니다."));
        // 이미 제거된 팀을 다시 제거하면 currentTeams만 한 번 더 줄었다(2026-12-03)
        if (leagueTeam.isWithdrawn()) {
            throw new IllegalArgumentException("이미 리그에서 제외된 팀입니다.");
        }

        leagueTeam.setWithdrawn(true);
        leagueTeamRepository.save(leagueTeam);

        league.setCurrentTeams(Math.max(0, (league.getCurrentTeams() != null ? league.getCurrentTeams() : 0) - 1));
        leagueRepository.save(league);
    }

    /**
     * 사용자 리그 참여 신청 (팀 OWNER 전용)
     * - 캐시 차감 (participationPoints > 0)
     * - 팀 배정 자동 처리
     * - 팀 전체 멤버 알림 발송
     */
    @Transactional
    public LeagueDto.LeagueTeamResponse applyToLeague(String leagueUid, String userUid) {
        // 리그 행 잠금을 첫 조회로 — 없으면 연타 시 두 요청이 "이미 참여" 확인을 함께 통과해 참가비가 두 번 빠지고
        // LeagueTeam이 두 개 생기며, 최대 팀 수도 넘을 수 있었다(2026-12-01)
        League league = leagueRepository.findByUidForUpdate(leagueUid)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 리그입니다."));

        // 모집 중인 리그만 참가 가능 (IN_PROGRESS / COMPLETED 차단 — 캐시 차감 방지)
        if (league.getStatus() != League.LeagueStatus.RECRUITING) {
            throw new IllegalArgumentException("모집 중인 리그만 참가 신청이 가능합니다.");
        }

        // 사용자가 OWNER인 ACTIVE 팀 조회
        List<Team> ownedTeams = teamRepository.findByOwnerUid(userUid);
        Team team = ownedTeams.stream()
                .filter(t -> t.getStatus() == Team.TeamStatus.ACTIVE)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("운영 중인 팀이 없습니다. 팀 운영자만 리그에 참여할 수 있습니다."));

        // 이미 참여한 팀 여부 확인
        LeagueTeam joined = leagueTeamRepository.findByLeagueUidAndTeamUid(leagueUid, team.getUid()).orElse(null);
        if (joined != null) {
            throw new IllegalArgumentException(joined.isWithdrawn()
                    ? "리그에서 제외된 팀입니다. 다시 참가하려면 관리자에게 문의해주세요."
                    : "이미 리그에 참여한 팀입니다.");
        }

        // 최대 팀 수 확인 — 실제 LeagueTeam 카운트 기준 (탈퇴/withdrawn 팀 제외, currentTeams 동기화 어긋남 방지)
        long actualCount = leagueTeamRepository.countByLeagueUidAndWithdrawnFalse(leagueUid);
        if (league.getMaxTeams() != null && actualCount >= league.getMaxTeams()) {
            throw new IllegalArgumentException("리그 최대 참가 팀 수에 도달했습니다.");
        }

        // 캐시 차감 (참여 포인트가 있는 경우)
        int points = league.getParticipationPoints() != null ? league.getParticipationPoints() : 0;
        if (points > 0) {
            cashService.use(CashDto.UseRequest.builder()
                    .amount(points)
                    .description("리그 참여비 - " + league.getName())
                    .referenceUid(leagueUid)
                    .referenceType("LEAGUE")
                    .build(), userUid);
        }

        // LeagueTeam 생성
        LeagueTeam leagueTeam = LeagueTeam.builder()
                .leagueUid(leagueUid)
                .teamUid(team.getUid())
                .ranking(0)
                .played(0)
                .wins(0)
                .draws(0)
                .losses(0)
                .goalsFor(0)
                .goalsAgainst(0)
                .goalDifference(0)
                .points(0)
                .mannerScore(0.0)
                .build();
        leagueTeamRepository.save(leagueTeam);

        league.setCurrentTeams((league.getCurrentTeams() != null ? league.getCurrentTeams() : 0) + 1);
        leagueRepository.save(league);

        // 팀 전체 APPROVED 멤버에게 알림 발송
        List<TeamMember> members = teamMemberRepository.findByTeamUidAndStatus(team.getUid(), TeamMember.MemberStatus.APPROVED);
        String actionUrl = "/league-detail/" + leagueUid;
        for (TeamMember member : members) {
            notificationService.createNotification(
                    member.getUserUid(),
                    Notification.NotificationType.LEAGUE,
                    "리그 참여 완료",
                    "우리 팀이 '" + league.getName() + "'에 참여했습니다.",
                    leagueUid,
                    "LEAGUE",
                    actionUrl
            );
        }

        return LeagueDto.LeagueTeamResponse.builder()
                .teamUid(team.getUid())
                .teamName(team.getName())
                .leagueName(league.getName())
                .ranking(0)
                .points(0)
                .build();
    }

    /**
     * 리그 매치 생성 (최고관리자 전용)
     */
    @Transactional
    public LeagueDto.MatchResponse createLeagueMatch(LeagueDto.CreateMatchRequest request) {
        League league = leagueRepository.findByUid(request.getLeagueUid())
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 리그입니다."));

        // 홈/원정이 같거나 리그 참가 팀이 아니면 결과를 입력해도 전적(updateTeamStats)이 조용히 반영되지 않았다(2026-12-03)
        if (request.getHomeTeamUid() == null || request.getAwayTeamUid() == null) {
            throw new IllegalArgumentException("홈팀과 원정팀을 선택해주세요.");
        }
        if (request.getHomeTeamUid().equals(request.getAwayTeamUid())) {
            throw new IllegalArgumentException("홈팀과 원정팀이 같을 수 없습니다.");
        }
        for (String teamUid : new String[]{request.getHomeTeamUid(), request.getAwayTeamUid()}) {
            boolean active = leagueTeamRepository.findByLeagueUidAndTeamUid(league.getUid(), teamUid)
                    .map(lt -> !lt.isWithdrawn())
                    .orElse(false);
            if (!active) {
                throw new IllegalArgumentException("리그에 참가 중인 팀만 경기에 배정할 수 있습니다.");
            }
        }

        LeagueMatch match = LeagueMatch.builder()
                .leagueUid(request.getLeagueUid())
                .homeTeamUid(request.getHomeTeamUid())
                .awayTeamUid(request.getAwayTeamUid())
                .matchDate(request.getMatchDate())
                .matchTime(request.getMatchTime())
                .durationMinutes(request.getDurationMinutes())
                .stadiumName(request.getStadiumName())
                .stadiumAddress(request.getStadiumAddress())
                .status(LeagueMatch.MatchStatus.SCHEDULED)
                .round(request.getRound())
                .build();

        match = leagueMatchRepository.save(match);
        return toMatchResponse(match);
    }

    @Transactional
    public LeagueDto.MatchResponse updateLeagueMatch(String matchUid, LeagueDto.UpdateMatchRequest request) {
        LeagueMatch match = leagueMatchRepository.findByUid(matchUid)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 경기입니다."));

        if (request.getMatchDate() != null) match.setMatchDate(request.getMatchDate());
        if (request.getMatchTime() != null) match.setMatchTime(request.getMatchTime());
        if (request.getDurationMinutes() != null) match.setDurationMinutes(request.getDurationMinutes());
        if (request.getRound() != null) match.setRound(request.getRound());
        if (request.getStadiumName() != null) match.setStadiumName(request.getStadiumName());
        if (request.getStadiumAddress() != null) match.setStadiumAddress(request.getStadiumAddress());

        match = leagueMatchRepository.save(match);
        return toMatchResponse(match);
    }

    /**
     * [관리자] 리그 경기 삭제
     * - COMPLETED 경기면 팀 전적 역산
     * - APPROVED 신청자 전원에게 취소 알림 발송
     * - LeagueMatchApplication 삭제 후 LeagueMatch 삭제
     */
    @Transactional
    public void deleteLeagueMatch(String matchUid) {
        LeagueMatch match = leagueMatchRepository.findByUidForUpdate(matchUid)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 경기입니다."));

        // COMPLETED 경기면 전적 역산
        if (match.getStatus() == LeagueMatch.MatchStatus.COMPLETED) {
            reverseTeamStats(match);
        }

        // APPROVED 신청자에게 취소 알림
        List<LeagueMatchApplication> approvedApps = leagueMatchApplicationRepository
                .findByLeagueMatchUidAndStatus(matchUid, LeagueMatchApplication.ApplicationStatus.APPROVED);

        Team homeTeam = teamRepository.findByUid(match.getHomeTeamUid()).orElse(null);
        Team awayTeam = teamRepository.findByUid(match.getAwayTeamUid()).orElse(null);
        String matchTitle = (homeTeam != null ? homeTeam.getName() : "홈팀")
                + " vs " + (awayTeam != null ? awayTeam.getName() : "원정팀");

        for (LeagueMatchApplication app : approvedApps) {
            notificationService.createNotification(
                    app.getUserUid(),
                    Notification.NotificationType.MATCH,
                    "경기가 취소되었습니다",
                    "'" + matchTitle + "' 경기가 관리자에 의해 삭제되었습니다.",
                    matchUid,
                    "LEAGUE_MATCH",
                    null
            );
        }

        // 신청 내역, 점수 제출 내역 및 경기 삭제
        leagueMatchApplicationRepository.deleteByLeagueMatchUid(matchUid);
        leagueMatchScoreSubmissionRepository.deleteByMatchUid(matchUid);
        leagueMatchRepository.delete(match);
    }

    /**
     * [팀 관리자] 경기 점수 제출
     * - 홈/원정팀의 OWNER 또는 MANAGER만 가능
     * - 경기 종료 후(matchDate+matchTime 이후)에만 가능
     * - 양측 제출 점수 일치 시 자동 확정, 불일치 시 양측 알림
     */
    @Transactional
    public void submitManagerScore(String matchUid, String userUid, LeagueDto.ScoreSubmitRequest request) {
        LeagueMatch match = leagueMatchRepository.findByUidForUpdate(matchUid)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 경기입니다."));

        if (match.getStatus() == LeagueMatch.MatchStatus.CANCELLED) {
            throw new IllegalArgumentException("취소된 경기입니다.");
        }
        if (match.getStatus() == LeagueMatch.MatchStatus.COMPLETED) {
            throw new IllegalArgumentException("이미 확정된 경기입니다.");
        }
        if (!isMatchEnded(match)) {
            throw new IllegalArgumentException("경기가 아직 종료되지 않았습니다.");
        }

        Team homeTeam = teamRepository.findByUid(match.getHomeTeamUid()).orElse(null);
        Team awayTeam = teamRepository.findByUid(match.getAwayTeamUid()).orElse(null);

        String submittingTeamUid;
        if (isTeamManagerOrOwner(homeTeam, userUid)) {
            submittingTeamUid = match.getHomeTeamUid();
        } else if (isTeamManagerOrOwner(awayTeam, userUid)) {
            submittingTeamUid = match.getAwayTeamUid();
        } else {
            throw new IllegalArgumentException("해당 경기의 팀 관리자만 점수를 제출할 수 있습니다.");
        }

        // 기존 제출이 있으면 수정, 없으면 신규 생성
        LeagueMatchScoreSubmission submission = leagueMatchScoreSubmissionRepository
                .findByMatchUidAndTeamUid(matchUid, submittingTeamUid)
                .orElse(LeagueMatchScoreSubmission.builder()
                        .matchUid(matchUid)
                        .teamUid(submittingTeamUid)
                        .build());
        submission.setSubmittedByUid(userUid);
        submission.setHomeScore(request.getHomeScore());
        submission.setAwayScore(request.getAwayScore());
        leagueMatchScoreSubmissionRepository.save(submission);

        tryConfirmMatchScore(match);
    }

    private boolean isMatchEnded(LeagueMatch match) {
        java.time.LocalDate date = match.getMatchDate();
        if (date == null) return false;
        java.time.LocalDateTime endAt = match.getMatchTime() != null
                ? java.time.LocalDateTime.of(date, match.getMatchTime())
                : date.atTime(23, 59, 59);
        return java.time.LocalDateTime.now().isAfter(endAt);
    }

    private void tryConfirmMatchScore(LeagueMatch match) {
        List<LeagueMatchScoreSubmission> submissions = leagueMatchScoreSubmissionRepository.findByMatchUid(match.getUid());

        LeagueMatchScoreSubmission homeSub = submissions.stream()
                .filter(s -> s.getTeamUid().equals(match.getHomeTeamUid())).findFirst().orElse(null);
        LeagueMatchScoreSubmission awaySub = submissions.stream()
                .filter(s -> s.getTeamUid().equals(match.getAwayTeamUid())).findFirst().orElse(null);

        if (homeSub == null || awaySub == null) return;

        if (homeSub.getHomeScore().equals(awaySub.getHomeScore())
                && homeSub.getAwayScore().equals(awaySub.getAwayScore())) {
            // 점수 일치 → 기존 결과 입력 로직 재사용
            LeagueDto.MatchResultRequest req = new LeagueDto.MatchResultRequest();
            req.setMatchUid(match.getUid());
            req.setHomeScore(homeSub.getHomeScore());
            req.setAwayScore(homeSub.getAwayScore());
            updateMatchResult(req);
        } else {
            notifyScoreMismatch(match);
        }
    }

    private void notifyScoreMismatch(LeagueMatch match) {
        String actionUrl = "/match-detail/" + match.getUid() + "?type=league&leagueUid=" + match.getLeagueUid();
        String dateTimeBody = formatMatchDateTime(match);
        String[] teamUids = {match.getHomeTeamUid(), match.getAwayTeamUid()};
        String[] opponentUids = {match.getAwayTeamUid(), match.getHomeTeamUid()};
        for (int i = 0; i < teamUids.length; i++) {
            String teamUid = teamUids[i];
            String opponentName = teamRepository.findByUid(opponentUids[i])
                    .map(Team::getName).orElse("상대팀");
            List<TeamMember> managers = teamMemberRepository
                    .findByTeamUidAndStatus(teamUid, TeamMember.MemberStatus.APPROVED)
                    .stream()
                    .filter(m -> m.getRole() == TeamMember.MemberRole.OWNER
                            || m.getRole() == TeamMember.MemberRole.MANAGER)
                    .collect(Collectors.toList());
            for (TeamMember manager : managers) {
                notificationService.createNotification(
                        manager.getUserUid(),
                        Notification.NotificationType.MATCH,
                        "경기 점수 불일치 확인 필요 - " + opponentName,
                        dateTimeBody + "\n상대 팀과 점수가 일치하지 않습니다. 점수를 다시 확인하고 수정해 주세요.",
                        match.getUid(),
                        "LEAGUE_MATCH",
                        actionUrl
                );
            }
        }
    }

    private String formatMatchDateTime(LeagueMatch match) {
        if (match.getMatchDate() == null) return "경기";
        LocalDate date = match.getMatchDate();
        String[] days = {"", "월요일", "화요일", "수요일", "목요일", "금요일", "토요일", "일요일"};
        String dayName = days[date.getDayOfWeek().getValue()];
        String timePart = "";
        if (match.getMatchTime() != null) {
            LocalTime time = match.getMatchTime();
            int hour = time.getHour();
            int minute = time.getMinute();
            String ampm = hour < 12 ? "오전" : "오후";
            int displayHour = hour == 0 ? 12 : (hour > 12 ? hour - 12 : hour);
            timePart = " " + ampm + " " + displayHour + "시";
            if (minute > 0) timePart += " " + minute + "분";
        }
        return String.format("%d년 %d월 %d일 %s%s 경기",
                date.getYear(), date.getMonthValue(), date.getDayOfMonth(), dayName, timePart);
    }

    /**
     * 리그 참가 팀 목록 조회
     */
    @Transactional(readOnly = true)
    public List<LeagueDto.LeagueTeamResponse> getLeagueTeams(String leagueUid) {
        List<LeagueTeam> leagueTeams = leagueTeamRepository.findByLeagueUidOrderByRanking(leagueUid);
        League league = leagueRepository.findByUid(leagueUid).orElse(null);

        return leagueTeams.stream()
                .filter(lt -> !lt.isWithdrawn())
                .map(lt -> {
                    Team team = teamRepository.findByUid(lt.getTeamUid()).orElse(null);
                    if (team == null) return null;
                    return LeagueDto.LeagueTeamResponse.builder()
                            .teamUid(team.getUid())
                            .teamCode(team.getTeamCode())
                            .teamName(team.getName())
                            .teamLogoUrl(team.getLogoFileUid())
                            .leagueUid(leagueUid)
                            .leagueName(league != null ? league.getName() : "")
                            .regionSido(league != null ? league.getRegionSido() : "")
                            .regionSigungu(league != null ? league.getRegionSigungu() : "")
                            .ranking(lt.getRanking())
                            .points(lt.getPoints())
                            .build();
                })
                .filter(response -> response != null)
                .collect(Collectors.toList());
    }

    /**
     * 전체 리그 참가 팀 목록 조회 (지역/리그/키워드 필터 + 페이징)
     */
    @Transactional(readOnly = true)
    public Page<LeagueDto.LeagueTeamResponse> getAllLeagueTeams(
            String regionSido, String regionSigungu, String leagueUid, String keyword, Pageable pageable) {

        // 1. 필터 조건에 맞는 리그 목록 수집
        Map<String, League> leagueCache = new HashMap<>();

        if (leagueUid != null && !leagueUid.isEmpty()) {
            leagueRepository.findByUid(leagueUid).ifPresent(l -> leagueCache.put(l.getUid(), l));
        } else {
            List<League> allLeagues = leagueRepository.findAll();
            for (League l : allLeagues) {
                if (l.getStatus() != League.LeagueStatus.IN_PROGRESS
                        && l.getStatus() != League.LeagueStatus.RECRUITING) continue;
                // 시/군/구 우선 매칭 — 시/군/구가 지정되면 도는 무시 (시/군/구 이름은 사실상 고유)
                if (regionSigungu != null && !regionSigungu.isEmpty()) {
                    if (!regionSigungu.equals(l.getRegionSigungu())) continue;
                } else if (regionSido != null && !regionSido.isEmpty()) {
                    if (!regionSido.equals(l.getRegionSido())) continue;
                }
                leagueCache.put(l.getUid(), l);
            }
        }

        if (leagueCache.isEmpty()) {
            return new PageImpl<>(Collections.emptyList(), pageable, 0);
        }

        // 2. 해당 리그 팀 목록 조회
        List<String> targetLeagueUids = new ArrayList<>(leagueCache.keySet());
        List<LeagueTeam> leagueTeams = leagueTeamRepository.findByLeagueUidIn(targetLeagueUids);

        // 3. 팀 정보 매핑 + 키워드 필터
        // withdrawn 팀은 제외하되, 팀 삭제로 인한 자동 withdrawn 처리는 예외적으로 노출 (deleted=true)
        List<LeagueDto.LeagueTeamResponse> responses = leagueTeams.stream()
                .map(lt -> {
                    Team team = teamRepository.findByUid(lt.getTeamUid()).orElse(null);
                    if (team == null) return null;
                    boolean deleted = team.getStatus() == Team.TeamStatus.DELETED;
                    if (lt.isWithdrawn() && !deleted) return null;
                    if (keyword != null && !keyword.isEmpty()
                            && !team.getName().contains(keyword)) return null;
                    League league = leagueCache.get(lt.getLeagueUid());
                    return LeagueDto.LeagueTeamResponse.builder()
                            .teamUid(team.getUid())
                            .teamCode(team.getTeamCode())
                            .teamName(team.getName())
                            .teamLogoUrl(team.getLogoFileUid())
                            .leagueUid(lt.getLeagueUid())
                            .leagueName(league != null ? league.getName() : "")
                            .regionSido(league != null ? league.getRegionSido() : "")
                            .regionSigungu(league != null ? league.getRegionSigungu() : "")
                            .ranking(lt.getRanking())
                            .points(lt.getPoints())
                            .deleted(deleted)
                            .build();
                })
                .filter(r -> r != null)
                .collect(Collectors.toList());

        // 4. 인메모리 페이징
        int total = responses.size();
        int start = (int) pageable.getOffset();
        int end = Math.min(start + pageable.getPageSize(), total);

        if (start >= total) {
            return new PageImpl<>(Collections.emptyList(), pageable, total);
        }

        return new PageImpl<>(responses.subList(start, end), pageable, total);
    }

    /**
     * 지역별 다가오는 리그 경기 조회 (모든 리그 통합)
     */
    @Transactional(readOnly = true)
    public List<LeagueDto.MatchResponse> getUpcomingMatchesByRegion(String regionSigungu, int limit) {
        LocalDate today = LocalDate.now();
        Pageable pageable = PageRequest.of(0, limit);
        List<LeagueMatch> matches;

        if (regionSigungu != null && !regionSigungu.isEmpty()) {
            matches = leagueMatchRepository.findUpcomingByRegionSigungu(regionSigungu, today, pageable);
        } else {
            matches = leagueMatchRepository.findUpcomingAll(today, pageable);
        }

        return matches.stream()
                .map(this::toMatchResponse)
                .collect(Collectors.toList());
    }

    private LeagueDto.ListResponse toListResponse(League league) {
        String sigungu = league.getRegionSigungu() != null ? league.getRegionSigungu() : "";
        return LeagueDto.ListResponse.builder()
                .uid(league.getUid())
                .name(league.getName())
                .season(league.getSeason())
                .region((league.getRegionSido() != null ? league.getRegionSido() : "") + (sigungu.isEmpty() ? "" : " " + sigungu))
                .regionSido(league.getRegionSido())
                .regionSigungu(league.getRegionSigungu())
                .startDate(league.getStartDate())
                .endDate(league.getEndDate())
                .currentTeams(league.getCurrentTeams())
                .maxTeams(league.getMaxTeams())
                .status(league.getStatus())
                .build();
    }

    @Transactional(readOnly = true)
    public LeagueDto.MatchResponse getLeagueMatchDetail(String matchUid) {
        return getLeagueMatchDetail(matchUid, null);
    }

    @Transactional(readOnly = true)
    public LeagueDto.MatchResponse getLeagueMatchDetail(String matchUid, String userUid) {
        LeagueMatch match = leagueMatchRepository.findByUid(matchUid)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 리그 경기입니다."));
        return toMatchResponse(match, userUid);
    }

    private LeagueDto.MatchResponse toMatchResponse(LeagueMatch match) {
        return toMatchResponse(match, null);
    }

    private LeagueDto.MatchResponse toMatchResponse(LeagueMatch match, String currentUserUid) {
        return toMatchResponses(Collections.singletonList(match), currentUserUid).get(0);
    }

    /**
     * 경기 목록을 응답 DTO로 변환 (배치 조회로 N+1 방지)
     * 경기 수와 무관하게 고정된 수의 쿼리만 실행된다.
     */
    private List<LeagueDto.MatchResponse> toMatchResponses(List<LeagueMatch> matches, String currentUserUid) {
        if (matches.isEmpty()) {
            return Collections.emptyList();
        }

        Set<String> teamUidSet = new HashSet<>();
        Set<String> matchUidSet = new HashSet<>();
        for (LeagueMatch match : matches) {
            teamUidSet.add(match.getHomeTeamUid());
            teamUidSet.add(match.getAwayTeamUid());
            matchUidSet.add(match.getUid());
        }
        List<String> teamUids = new ArrayList<>(teamUidSet);
        List<String> matchUids = new ArrayList<>(matchUidSet);

        Map<String, League> leagueMap = matches.stream()
                .map(LeagueMatch::getLeagueUid)
                .distinct()
                .map(leagueUid -> leagueRepository.findByUid(leagueUid).orElse(null))
                .filter(league -> league != null)
                .collect(Collectors.toMap(League::getUid, league -> league));

        Map<String, Team> teamMap = teamRepository.findAllById(teamUids).stream()
                .collect(Collectors.toMap(Team::getUid, team -> team));

        List<LeagueMatchApplication> approvedApps = leagueMatchApplicationRepository
                .findByLeagueMatchUidInAndStatus(matchUids, LeagueMatchApplication.ApplicationStatus.APPROVED);
        Map<String, List<LeagueMatchApplication>> appsByMatch = approvedApps.stream()
                .collect(Collectors.groupingBy(LeagueMatchApplication::getLeagueMatchUid));

        List<String> participantUserUids = approvedApps.stream()
                .map(LeagueMatchApplication::getUserUid).distinct().collect(Collectors.toList());
        Map<String, User> participantUserMap = participantUserUids.isEmpty() ? Collections.emptyMap()
                : userRepository.findAllById(participantUserUids).stream()
                        .collect(Collectors.toMap(User::getUid, u -> u));

        List<LeagueTeam> leagueTeams = leagueTeamRepository.findByTeamUidIn(teamUids);
        Map<String, List<LeagueTeam>> leagueTeamsByTeam = leagueTeams.stream()
                .collect(Collectors.groupingBy(LeagueTeam::getTeamUid));

        List<TeamMember> approvedMembers = teamMemberRepository
                .findByTeamUidInAndStatus(teamUids, TeamMember.MemberStatus.APPROVED);
        Map<String, List<TeamMember>> membersByTeam = approvedMembers.stream()
                .collect(Collectors.groupingBy(TeamMember::getTeamUid));

        List<LeagueMatchScoreSubmission> submissions = leagueMatchScoreSubmissionRepository.findByMatchUidIn(matchUids);
        Map<String, List<LeagueMatchScoreSubmission>> submissionsByMatch = submissions.stream()
                .collect(Collectors.groupingBy(LeagueMatchScoreSubmission::getMatchUid));

        boolean hasUser = currentUserUid != null && !currentUserUid.isEmpty();
        Set<String> ratedMatchUids = hasUser
                ? mannerRatingRepository.findByRaterUserUidAndMatchUidIn(currentUserUid, matchUids).stream()
                        .map(MannerRating::getMatchUid).collect(Collectors.toSet())
                : Collections.emptySet();

        LocalDate today = LocalDate.now();
        List<LeagueDto.MatchResponse> responses = new ArrayList<>();
        for (LeagueMatch match : matches) {
            Team homeTeam = teamMap.get(match.getHomeTeamUid());
            Team awayTeam = teamMap.get(match.getAwayTeamUid());
            League league = leagueMap.get(match.getLeagueUid());

            List<LeagueMatchApplication> matchApps = appsByMatch.getOrDefault(match.getUid(), Collections.emptyList());
            List<LeagueDto.LeagueMatchParticipant> participants = matchApps.stream()
                    .map(app -> {
                        User u = participantUserMap.get(app.getUserUid());
                        Team t = teamMap.get(app.getTeamUid());
                        return LeagueDto.LeagueMatchParticipant.builder()
                                .uid(app.getUserUid())
                                .name(u != null ? u.getActualName() : "알 수 없음")
                                .teamUid(app.getTeamUid())
                                .teamName(t != null ? t.getName() : "")
                                .profileImageUrl(u != null ? u.getProfileImageUrl() : null)
                                .build();
                    })
                    .collect(Collectors.toList());

            List<TeamMember> homeMembers = membersByTeam.getOrDefault(match.getHomeTeamUid(), Collections.emptyList());
            List<TeamMember> awayMembers = membersByTeam.getOrDefault(match.getAwayTeamUid(), Collections.emptyList());

            boolean alreadyApplied = false;
            boolean hasRatedManner = false;
            boolean isTeamOwner = false;
            String myTeamUid = null;
            if (hasUser) {
                alreadyApplied = matchApps.stream().anyMatch(a -> a.getUserUid().equals(currentUserUid));
                hasRatedManner = ratedMatchUids.contains(match.getUid());
                isTeamOwner = isTeamManagerOrOwner(homeTeam, currentUserUid, homeMembers)
                        || isTeamManagerOrOwner(awayTeam, currentUserUid, awayMembers);
                if (homeMembers.stream().anyMatch(m -> m.getUserUid().equals(currentUserUid))) {
                    myTeamUid = match.getHomeTeamUid();
                } else if (awayMembers.stream().anyMatch(m -> m.getUserUid().equals(currentUserUid))) {
                    myTeamUid = match.getAwayTeamUid();
                }
            }

            int[] homeRecord = sumRecord(leagueTeamsByTeam.getOrDefault(match.getHomeTeamUid(), Collections.emptyList()));
            int[] awayRecord = sumRecord(leagueTeamsByTeam.getOrDefault(match.getAwayTeamUid(), Collections.emptyList()));

            Double homeTeamAverageAge = averageAge(homeMembers, today);
            Double awayTeamAverageAge = averageAge(awayMembers, today);

            List<LeagueMatchScoreSubmission> matchSubmissions = submissionsByMatch.getOrDefault(match.getUid(), Collections.emptyList());
            LeagueMatchScoreSubmission homeSub = matchSubmissions.stream()
                    .filter(s -> s.getTeamUid().equals(match.getHomeTeamUid())).findFirst().orElse(null);
            LeagueMatchScoreSubmission awaySub = matchSubmissions.stream()
                    .filter(s -> s.getTeamUid().equals(match.getAwayTeamUid())).findFirst().orElse(null);

            LeagueDto.ScoreSubmissionInfo homeSubmissionInfo = homeSub == null ? null
                    : LeagueDto.ScoreSubmissionInfo.builder()
                            .teamUid(homeSub.getTeamUid()).homeScore(homeSub.getHomeScore())
                            .awayScore(homeSub.getAwayScore()).submittedByUid(homeSub.getSubmittedByUid()).build();
            LeagueDto.ScoreSubmissionInfo awaySubmissionInfo = awaySub == null ? null
                    : LeagueDto.ScoreSubmissionInfo.builder()
                            .teamUid(awaySub.getTeamUid()).homeScore(awaySub.getHomeScore())
                            .awayScore(awaySub.getAwayScore()).submittedByUid(awaySub.getSubmittedByUid()).build();

            boolean myTeamSubmitted = false;
            if (hasUser) {
                boolean isHomeMember = homeMembers.stream().anyMatch(m -> m.getUserUid().equals(currentUserUid));
                boolean isAwayMember = awayMembers.stream().anyMatch(m -> m.getUserUid().equals(currentUserUid));
                myTeamSubmitted = matchSubmissions.stream().anyMatch(s ->
                        (isHomeMember && s.getTeamUid().equals(match.getHomeTeamUid()))
                                || (isAwayMember && s.getTeamUid().equals(match.getAwayTeamUid())));
            }

            responses.add(LeagueDto.MatchResponse.builder()
                    .uid(match.getUid())
                    .leagueUid(match.getLeagueUid())
                    .leagueName(league != null ? league.getName() : "")
                    .leagueStatus(league != null ? league.getStatus() : null)
                    .homeTeamUid(match.getHomeTeamUid())
                    .homeTeamName(homeTeam != null ? homeTeam.getName() : "")
                    .homeTeamLogoUrl(homeTeam != null ? homeTeam.getLogoFileUid() : null)
                    .awayTeamUid(match.getAwayTeamUid())
                    .awayTeamName(awayTeam != null ? awayTeam.getName() : "")
                    .awayTeamLogoUrl(awayTeam != null ? awayTeam.getLogoFileUid() : null)
                    .matchDate(match.getMatchDate())
                    .matchTime(match.getMatchTime())
                    .durationMinutes(match.getDurationMinutes())
                    .stadiumName(match.getStadiumName())
                    .stadiumAddress(match.getStadiumAddress())
                    .homeScore(match.getHomeScore())
                    .awayScore(match.getAwayScore())
                    .status(match.getStatus())
                    .round(match.getRound())
                    .alreadyApplied(alreadyApplied)
                    .hasRatedManner(hasRatedManner)
                    .isTeamOwner(isTeamOwner)
                    .myTeamUid(myTeamUid)
                    .participants(participants)
                    .homeTeamHomeStadium(homeTeam != null ? homeTeam.getHomeStadium() : null)
                    .homeTeamMemberCount(homeTeam != null ? homeTeam.getMemberCount() : null)
                    .homeTeamTotalWins(homeRecord[0])
                    .homeTeamTotalDraws(homeRecord[1])
                    .homeTeamTotalLosses(homeRecord[2])
                    .awayTeamHomeStadium(awayTeam != null ? awayTeam.getHomeStadium() : null)
                    .awayTeamMemberCount(awayTeam != null ? awayTeam.getMemberCount() : null)
                    .awayTeamTotalWins(awayRecord[0])
                    .awayTeamTotalDraws(awayRecord[1])
                    .awayTeamTotalLosses(awayRecord[2])
                    .homeTeamAverageAge(homeTeamAverageAge)
                    .awayTeamAverageAge(awayTeamAverageAge)
                    .homeSubmission(homeSubmissionInfo)
                    .awaySubmission(awaySubmissionInfo)
                    .myTeamSubmitted(myTeamSubmitted)
                    .build());
        }
        return responses;
    }

    private Double averageAge(List<TeamMember> members, LocalDate today) {
        List<Integer> ages = new ArrayList<>();
        for (TeamMember member : members) {
            User u = member.getUser();
            if (u != null && u.getBirth() != null) {
                ages.add(Period.between(u.getBirth(), today).getYears());
            }
        }
        if (ages.isEmpty()) return null;
        return ages.stream().mapToInt(Integer::intValue).average().orElse(0.0);
    }

    private boolean isTeamManagerOrOwner(Team team, String userUid) {
        if (team == null || userUid == null) return false;
        if (userUid.equals(team.getOwnerUid())) return true;
        return teamMemberRepository.findByTeamUidAndUserUid(team.getUid(), userUid)
                .map(m -> m.getRole() == TeamMember.MemberRole.OWNER
                        || m.getRole() == TeamMember.MemberRole.MANAGER)
                .orElse(false);
    }

    private boolean isTeamManagerOrOwner(Team team, String userUid, List<TeamMember> teamMembers) {
        if (team == null || userUid == null) return false;
        if (userUid.equals(team.getOwnerUid())) return true;
        return teamMembers.stream()
                .filter(m -> m.getUserUid().equals(userUid))
                .anyMatch(m -> m.getRole() == TeamMember.MemberRole.OWNER
                        || m.getRole() == TeamMember.MemberRole.MANAGER);
    }

    /**
     * 리그 경기 참가 신청
     * - 참가 자격: 해당 LeagueMatch의 homeTeam 또는 awayTeam의 APPROVED 멤버만
     * - 시점: 경기 시작 전까지 (matchDate + matchTime이 현재보다 미래)
     * - 참가비: 무조건 무료
     * - 중복 신청 방지 (기존 CANCELLED 레코드는 상태 복원하여 재신청 허용)
     */
    @Transactional
    public void applyToLeagueMatch(String matchUid, String userUid) {
        LeagueMatch match = leagueMatchRepository.findByUidForUpdate(matchUid)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 리그 경기입니다."));

        if (match.getStatus() == LeagueMatch.MatchStatus.CANCELLED) {
            throw new IllegalArgumentException("취소된 경기입니다.");
        }
        if (isMatchStarted(match)) {
            throw new IllegalArgumentException("이미 시작된 경기는 신청할 수 없습니다.");
        }

        // 사용자의 소속 팀 — 홈팀 또는 원정팀 APPROVED 멤버 여부 확인
        String belongingTeamUid = null;
        TeamMember belongingMember = teamMemberRepository
                .findByTeamUidAndUserUid(match.getHomeTeamUid(), userUid)
                .filter(m -> m.getStatus() == TeamMember.MemberStatus.APPROVED)
                .orElse(null);
        if (belongingMember != null) {
            belongingTeamUid = match.getHomeTeamUid();
        } else {
            belongingMember = teamMemberRepository
                    .findByTeamUidAndUserUid(match.getAwayTeamUid(), userUid)
                    .filter(m -> m.getStatus() == TeamMember.MemberStatus.APPROVED)
                    .orElse(null);
            if (belongingMember != null) {
                belongingTeamUid = match.getAwayTeamUid();
            }
        }
        if (belongingTeamUid == null || belongingMember == null) {
            throw new IllegalArgumentException("해당 경기에 참여하는 팀의 승인된 멤버만 신청할 수 있습니다.");
        }
        if (belongingMember.isFeeOverdue()) {
            throw new IllegalArgumentException("월 회비 미납으로 리그 경기 신청이 제한되었습니다. 회비 납부 후 다시 시도해주세요.");
        }

        // 기존 신청 레코드가 있으면 상태 복원 (재신청)
        LeagueMatchApplication application = leagueMatchApplicationRepository
                .findByLeagueMatchUidAndUserUid(matchUid, userUid)
                .orElse(null);
        if (application != null) {
            if (application.getStatus() == LeagueMatchApplication.ApplicationStatus.APPROVED) {
                throw new IllegalArgumentException("이미 신청한 경기입니다.");
            }
            application.setStatus(LeagueMatchApplication.ApplicationStatus.APPROVED);
            application.setTeamUid(belongingTeamUid);
            application.setProcessedDate(java.time.LocalDateTime.now());
        } else {
            application = LeagueMatchApplication.builder()
                    .leagueMatchUid(matchUid)
                    .teamUid(belongingTeamUid)
                    .userUid(userUid)
                    .status(LeagueMatchApplication.ApplicationStatus.APPROVED)
                    .build();
        }
        leagueMatchApplicationRepository.save(application);
    }

    /**
     * 리그 경기 참가 신청 취소
     * - 취소 기한: match_config.cancelDaysBeforeMatch (N일 전까지)
     */
    @Transactional
    public void cancelLeagueMatchApplication(String matchUid, String userUid) {
        LeagueMatch match = leagueMatchRepository.findByUidForUpdate(matchUid)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 리그 경기입니다."));

        LeagueMatchApplication application = leagueMatchApplicationRepository
                .findByLeagueMatchUidAndUserUid(matchUid, userUid)
                .filter(a -> a.getStatus() == LeagueMatchApplication.ApplicationStatus.APPROVED)
                .orElseThrow(() -> new IllegalArgumentException("신청 내역을 찾을 수 없습니다."));

        if (match.getMatchDate() == null) {
            throw new IllegalArgumentException("경기 일자 정보가 없습니다.");
        }
        MatchConfig config = matchConfigRepository.findByUid("default")
                .orElse(MatchConfig.builder().uid("default").cancelDaysBeforeMatch(1).build());
        LocalDate cancelDeadline = LocalDate.now().plusDays(config.getCancelDaysBeforeMatch());
        if (!match.getMatchDate().isAfter(cancelDeadline)) {
            throw new IllegalArgumentException(
                    "취소 기한이 지났습니다. 경기 " + config.getCancelDaysBeforeMatch() + "일 전까지만 취소 가능합니다.");
        }

        application.setStatus(LeagueMatchApplication.ApplicationStatus.CANCELLED);
        application.setProcessedDate(java.time.LocalDateTime.now());
        leagueMatchApplicationRepository.save(application);
    }

    /**
     * 내 리그 경기 신청 내역 조회
     */
    @Transactional(readOnly = true)
    public List<LeagueDto.MyLeagueMatchApplicationResponse> getMyLeagueMatchApplications(String userUid) {
        List<LeagueMatchApplication> apps = leagueMatchApplicationRepository
                .findByUserUidOrderByCreatedDateDesc(userUid);
        List<LeagueDto.MyLeagueMatchApplicationResponse> result = new ArrayList<>();
        for (LeagueMatchApplication app : apps) {
            LeagueMatch match = leagueMatchRepository.findByUid(app.getLeagueMatchUid()).orElse(null);
            if (match == null) continue;
            Team homeTeam = teamRepository.findByUid(match.getHomeTeamUid()).orElse(null);
            Team awayTeam = teamRepository.findByUid(match.getAwayTeamUid()).orElse(null);
            League league = leagueRepository.findByUid(match.getLeagueUid()).orElse(null);
            result.add(LeagueDto.MyLeagueMatchApplicationResponse.builder()
                    .applicationUid(app.getUid())
                    .leagueMatchUid(match.getUid())
                    .leagueName(league != null ? league.getName() : "")
                    .homeTeamName(homeTeam != null ? homeTeam.getName() : "")
                    .awayTeamName(awayTeam != null ? awayTeam.getName() : "")
                    .stadiumName(match.getStadiumName())
                    .matchDate(match.getMatchDate())
                    .matchTime(match.getMatchTime() != null ? match.getMatchTime().toString() : null)
                    .matchStatus(match.getStatus() != null ? match.getStatus().name() : "")
                    .applicationStatus(app.getStatus() != null ? app.getStatus().name() : "")
                    .appliedAt(app.getCreatedDate())
                    .build());
        }
        return result;
    }

    private boolean isMatchStarted(LeagueMatch match) {
        java.time.LocalDate date = match.getMatchDate();
        if (date == null) return false;
        java.time.LocalDateTime startAt = match.getMatchTime() != null
                ? java.time.LocalDateTime.of(date, match.getMatchTime())
                : date.atTime(23, 59, 59);
        return java.time.LocalDateTime.now().isAfter(startAt);
    }

    private int[] sumRecord(List<LeagueTeam> leagueTeams) {
        int wins = 0, draws = 0, losses = 0;
        for (LeagueTeam lt : leagueTeams) {
            wins += lt.getWins() != null ? lt.getWins() : 0;
            draws += lt.getDraws() != null ? lt.getDraws() : 0;
            losses += lt.getLosses() != null ? lt.getLosses() : 0;
        }
        return new int[]{wins, draws, losses};
    }
}
