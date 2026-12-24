import Vue from 'vue';
import VueRouter, { RouteConfig } from 'vue-router';
import { UserModule } from '@/store/modules/user';
import { PermissionModule } from '@/store/modules/permission';

Vue.use(VueRouter);

export const constantRoutes: Array<RouteConfig> = [
  {
    path: '/login',
    name: 'Login',
    component: () => import('@/views/login.vue'),
    meta: { hidden: true },
  },
  {
    path: '/',
    name: 'Index',
    component: () => import('@/layout/default.vue'),
    meta: { hidden: true },
    children: [
      {
        path: '',
        name: 'Home',
        component: () => import('@/views/home.vue'),
      },
      {
        path: 'setting',
        name: 'Setting',
        component: () => import('@/views/setting.vue'),
        meta: { hidden: true },
      },
    ],
  },
];

export const asyncRoutes: RouteConfig[] = [
  /* 대시보드 */
  {
    path: '/dashboard',
    component: () => import('@/layout/default.vue'),
    meta: { title: '대시보드', roles: ['ROLE_ADMIN'] },
    children: [
      {
        path: '',
        name: 'Dashboard',
        component: () => import('@/views/dashboard/index.vue'),
        meta: { title: '대시보드', roles: ['ROLE_ADMIN'] },
      },
    ],
  },

  /* 지역 관리 */
  {
    path: '/region',
    component: () => import('@/layout/default.vue'),
    meta: { title: '지역 관리', roles: ['ROLE_ADMIN'] },
    children: [
      {
        path: '',
        name: 'RegionList',
        component: () => import('@/views/region/index.vue'),
        meta: { title: '지역 관리', roles: ['ROLE_ADMIN'] },
      },
    ],
  },

  /* 리그 관리 */
  {
    path: '/league',
    component: () => import('@/layout/default.vue'),
    meta: { title: '리그 관리', roles: ['ROLE_ADMIN'] },
    children: [
      {
        path: '',
        name: 'LeagueList',
        component: () => import('@/views/league/index.vue'),
        meta: { title: '리그 목록', roles: ['ROLE_ADMIN'] },
      },
      {
        path: 'teams/:uid',
        name: 'LeagueTeams',
        component: () => import('@/views/league/teams.vue'),
        meta: { title: '팀 배정', roles: ['ROLE_ADMIN'], hidden: true },
      },
    ],
  },

  /* 유저 관리 */
  {
    path: '/user',
    component: () => import('@/layout/default.vue'),
    meta: { title: '유저 관리', roles: ['ROLE_ADMIN'] },
    children: [
      {
        path: '',
        name: 'UserList',
        component: () => import('@/views/user/index.vue'),
        meta: { title: '유저 관리', roles: ['ROLE_ADMIN'] },
      },
      {
        path: ':userUid/point-history',
        name: 'UserPointHistory',
        component: () => import('@/views/user/pointHistory.vue'),
        meta: { title: '포인트 내역', roles: ['ROLE_ADMIN'], hidden: true },
      },
      {
        path: 'cash-expired',
        name: 'CashExpiredLog',
        component: () => import('@/views/user/cashExpired.vue'),
        meta: { title: '캐시 소멸 내역', roles: ['ROLE_ADMIN'] },
      },
    ],
  },

  /* 배너 관리 */
  {
    path: '/banner',
    component: () => import('@/layout/default.vue'),
    meta: { title: '배너 관리', roles: ['ROLE_ADMIN'] },
    children: [
      {
        path: '',
        name: 'BannerList',
        component: () => import('@/views/banner/index.vue'),
        meta: { title: '배너 관리', roles: ['ROLE_ADMIN'] },
      },
    ],
  },

  /* 리그 구단주 관리 */
  {
    path: '/sponsor',
    component: () => import('@/layout/default.vue'),
    meta: { title: '리그 구단주 관리', roles: ['ROLE_ADMIN'] },
    children: [
      {
        path: 'fee',
        name: 'SponsorFee',
        component: () => import('@/views/sponsor/fee.vue'),
        meta: { title: '구단주 금액 설정', roles: ['ROLE_ADMIN'] },
      },
      {
        path: 'team-banner',
        name: 'TeamBanner',
        component: () => import('@/views/sponsor/team-banner.vue'),
        meta: { title: '팀별 배너 설정', roles: ['ROLE_ADMIN'] },
      },
    ],
  },

  /* 팀 삭제 요청 */
  {
    path: '/team/delete-requests',
    component: () => import('@/layout/default.vue'),
    meta: { title: '팀 삭제 요청', roles: ['ROLE_ADMIN'] },
    children: [
      {
        path: '',
        name: 'TeamDeleteRequest',
        component: () => import('@/views/team/deleteRequest.vue'),
        meta: { title: '팀 삭제 요청', roles: ['ROLE_ADMIN'] },
      },
    ],
  },

  /* 공지사항 관리 */
  {
    path: '/notice',
    component: () => import('@/layout/default.vue'),
    meta: { title: '공지사항 관리', roles: ['ROLE_ADMIN'] },
    children: [
      {
        path: '',
        name: 'NoticeManage',
        component: () => import('@/views/notice/index.vue'),
        meta: { title: '공지사항 관리', roles: ['ROLE_ADMIN'] },
      },
    ],
  },

  /* FAQ 관리 */
  {
    path: '/faq',
    component: () => import('@/layout/default.vue'),
    meta: { title: 'FAQ 관리', roles: ['ROLE_ADMIN'] },
    children: [
      {
        path: '',
        name: 'FaqManage',
        component: () => import('@/views/faq/index.vue'),
        meta: { title: 'FAQ 관리', roles: ['ROLE_ADMIN'] },
      },
    ],
  },

  /* 신고 관리 — 팀 게시글/댓글 신고 (App Store 심사 1.2) */
  {
    path: '/report',
    component: () => import('@/layout/default.vue'),
    meta: { title: '신고 관리', roles: ['ROLE_ADMIN'] },
    children: [
      {
        path: '',
        name: 'ReportManage',
        component: () => import('@/views/report/index.vue'),
        meta: { title: '신고 관리', roles: ['ROLE_ADMIN'] },
      },
    ],
  },

  /* 정산 관리 */
  {
    path: '/settlement',
    component: () => import('@/layout/default.vue'),
    meta: { title: '정산 관리', roles: ['ROLE_ADMIN'] },
    children: [
      {
        path: '',
        name: 'Settlement',
        component: () => import('@/views/settlement/index.vue'),
        meta: { title: '정산 관리', roles: ['ROLE_ADMIN'] },
      },
    ],
  },

  /* 전체설정 */
  {
    path: '/config',
    component: () => import('@/layout/default.vue'),
    meta: { title: '전체설정', roles: ['ROLE_ADMIN'] },
    children: [
      {
        path: '',
        name: 'GlobalConfig',
        component: () => import('@/views/config/index.vue'),
        meta: { title: '전체설정', roles: ['ROLE_ADMIN'] },
      },
    ],
  },

  { path: '*', redirect: '/dashboard', meta: { hidden: true } },
];

const createRouter = () => new VueRouter({
  scrollBehavior: () => ({ x: 0, y: 0 }),
  routes: constantRoutes,
});

const router = createRouter();

export function resetRouter() {
  const newRouter = createRouter();
  (router as any).matcher = (newRouter as any).matcher;
}

export default router;
