import request from '@/utils/request';

// 게시글/댓글 신고 · 사용자 차단 (App Store 심사 1.2 — backend api/report/CLAUDE.md 참고)
export type ReportTargetType = 'POST' | 'COMMENT';

export interface ReportAdd {
  targetType: ReportTargetType
  targetUid: string
  reason: string
  reasonDetail?: string
  blockUser?: boolean
}

export const reportContent = (data: ReportAdd) => request({
  url: '/client/report',
  method: 'post',
  data,
});

export const getBlockedUsers = () => request({
  url: '/client/block',
  method: 'get',
});

export const blockUser = (userUid: string) => request({
  url: `/client/block/${userUid}`,
  method: 'post',
});

export const unblockUser = (userUid: string) => request({
  url: `/client/block/${userUid}`,
  method: 'delete',
});
