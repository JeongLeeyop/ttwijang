import request from '@/utils/request';

export type ParticipantContextType = 'GUEST' | 'MATCH' | 'LEAGUE';

export interface ParticipantContact {
  uid: string
  name: string
  phone?: string
  gender?: number
  age?: number
  role?: string
  position?: string
  profileImageUrl?: string
}

// 경기 참여자 연락처 — 경기를 운영하는 팀의 운영자·매니저만 조회 가능
export function getParticipantContact(type: ParticipantContextType, refUid: string, userUid: string) {
  return request({
    url: '/participant-contact',
    method: 'get',
    params: { type, refUid, userUid },
  });
}
