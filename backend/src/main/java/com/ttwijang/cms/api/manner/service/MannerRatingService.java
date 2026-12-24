package com.ttwijang.cms.api.manner.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ttwijang.cms.api.league.repository.LeagueMatchApplicationRepository;
import com.ttwijang.cms.api.league.repository.LeagueMatchRepository;
import com.ttwijang.cms.api.manner.dto.MannerRatingDto;
import com.ttwijang.cms.api.manner.repository.MannerRatingRepository;
import com.ttwijang.cms.api.match.repository.FutsalMatchRepository;
import com.ttwijang.cms.api.team.repository.TeamRepository;
import com.ttwijang.cms.entity.FutsalMatch;
import com.ttwijang.cms.entity.LeagueMatch;
import com.ttwijang.cms.entity.LeagueMatchApplication;
import com.ttwijang.cms.entity.MannerRating;
import com.ttwijang.cms.entity.Team;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class MannerRatingService {

    private final MannerRatingRepository mannerRatingRepository;
    private final FutsalMatchRepository matchRepository;
    private final LeagueMatchRepository leagueMatchRepository;
    private final LeagueMatchApplicationRepository leagueMatchApplicationRepository;
    private final TeamRepository teamRepository;

    /**
     * 팀 매너 점수 평가
     */
    @Transactional
    public MannerRatingDto.RateResponse rateTeam(MannerRatingDto.RateTeamRequest request, String raterUserUid) {
        // FutsalMatch 또는 LeagueMatch 존재 및 완료 상태 확인
        FutsalMatch futsalMatch = matchRepository.findByUid(request.getMatchUid()).orElse(null);
        if (futsalMatch != null) {
            throw new IllegalArgumentException("일반 매치는 매너 점수 평가를 지원하지 않습니다.");
        } else {
            // 경기 행 잠금 — 연타 시 두 요청이 "이미 평가" 확인을 함께 통과해 평가가 두 번 쌓이는 것 방지(2026-12-03)
            LeagueMatch leagueMatch = leagueMatchRepository.findByUidForUpdate(request.getMatchUid())
                    .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 매치입니다."));
            if (leagueMatch.getStatus() != LeagueMatch.MatchStatus.COMPLETED) {
                throw new IllegalArgumentException("완료된 매치에서만 매너 점수를 평가할 수 있습니다.");
            }
            LeagueMatchApplication myApp = leagueMatchApplicationRepository
                    .findByLeagueMatchUidAndUserUid(request.getMatchUid(), raterUserUid)
                    .filter(a -> a.getStatus() == LeagueMatchApplication.ApplicationStatus.APPROVED)
                    .orElseThrow(() -> new IllegalArgumentException("해당 경기에 참가한 선수만 매너 점수를 평가할 수 있습니다."));
            // 평가 대상은 그 경기의 상대팀만(2026-12-03) — 확인이 없을 땐 아무 팀 UID로 요청해 경기와 무관한 팀이나
            // 자기 팀 점수를 매길 수 있었다(대상 팀마다 한 번씩이라 여러 팀에 반복 가능)
            if (myApp.getTeamUid() == null || (!myApp.getTeamUid().equals(leagueMatch.getHomeTeamUid())
                    && !myApp.getTeamUid().equals(leagueMatch.getAwayTeamUid()))) {
                throw new IllegalArgumentException("해당 경기에 참가한 선수만 매너 점수를 평가할 수 있습니다.");
            }
            String opponentTeamUid = leagueMatch.getHomeTeamUid().equals(myApp.getTeamUid())
                    ? leagueMatch.getAwayTeamUid()
                    : leagueMatch.getHomeTeamUid();
            if (!opponentTeamUid.equals(request.getRatedTeamUid())) {
                throw new IllegalArgumentException("상대팀만 평가할 수 있습니다.");
            }
        }

        // 평가 대상 팀 존재 확인
        Team ratedTeam = teamRepository.findByUid(request.getRatedTeamUid())
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 팀입니다."));

        // 이미 평가했는지 확인
        if (mannerRatingRepository.existsByMatchUidAndRaterUserUidAndRatedTeamUid(
                request.getMatchUid(), raterUserUid, request.getRatedTeamUid())) {
            throw new IllegalArgumentException("이미 해당 매치에서 매너 점수를 평가했습니다.");
        }

        // 매너 평가 저장
        MannerRating rating = MannerRating.builder()
                .raterUserUid(raterUserUid)
                .ratedTeamUid(request.getRatedTeamUid())
                .matchUid(request.getMatchUid())
                .targetType(MannerRating.RatingTargetType.TEAM)
                .score(request.getScore())
                .comment(request.getComment())
                .build();
        rating = mannerRatingRepository.save(rating);

        // 팀 평균 매너 점수 업데이트
        Double averageScore = mannerRatingRepository.getAverageScoreByTeamUid(request.getRatedTeamUid());
        if (averageScore != null) {
            ratedTeam.setMannerScore(Math.round(averageScore * 100.0) / 100.0);
            teamRepository.save(ratedTeam);
        }

        return MannerRatingDto.RateResponse.builder()
                .uid(rating.getUid())
                .ratedTeamUid(request.getRatedTeamUid())
                .averageScore(averageScore)
                .message("매너 점수가 등록되었습니다.")
                .build();
    }

    /**
     * 팀 매너 점수 조회
     */
    @Transactional(readOnly = true)
    public MannerRatingDto.TeamScoreResponse getTeamScore(String teamUid) {
        Double averageScore = mannerRatingRepository.getAverageScoreByTeamUid(teamUid);
        long totalRatings = mannerRatingRepository.countByRatedTeamUidAndTargetType(
                teamUid, MannerRating.RatingTargetType.TEAM);
        return MannerRatingDto.TeamScoreResponse.builder()
                .teamUid(teamUid)
                .averageScore(averageScore != null ? Math.round(averageScore * 100.0) / 100.0 : 0.0)
                .totalRatings(totalRatings)
                .build();
    }
}
