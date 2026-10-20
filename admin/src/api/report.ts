import request from '@/utils/request';

export type ReportStatus = 'PENDING' | 'REMOVED' | 'DISMISSED';

export function getReportList(params: { status?: ReportStatus, page?: number, size?: number }) {
  return request({ url: '/report', method: 'get', params });
}

/** REMOVED: 신고된 게시글/댓글 삭제, DISMISSED: 기각 */
export function processReport(uid: string, status: ReportStatus) {
  return request({ url: `/report/${uid}/${status}`, method: 'put' });
}
