<template>
  <div id="app">
    <!-- PC 접속 차단(2026-12-24) — 폰 브라우저·앱 웹뷰만. 정책 페이지는 예외(utils/deviceGuard.ts) -->
    <PcBlockNotice v-if="pcBlocked" />
    <router-view v-else />
  </div>
</template>

<script lang="ts">
import { Component, Vue } from 'vue-property-decorator';
import PcBlockNotice from '@/components/common/PcBlockNotice.vue';
import { isPcBlocked } from '@/utils/deviceGuard';

@Component({ components: { PcBlockNotice } })
export default class App extends Vue {
  get pcBlocked(): boolean {
    return isPcBlocked(this.$route.path);
  }
}
</script>

<style>
@import url("~@/assets/css/default.css");
@import url("~@/assets/css/style.css");
#app {
  font-family: Pretendard, SEBANG_Gothic_Regular, sans-serif;
  -webkit-font-smoothing: antialiased;
  -moz-osx-font-smoothing: grayscale;
  text-align: center;
  color: #000;
}

nav {
  padding: 30px;
}

nav a {
  font-weight: bold;
  color: #000;
}

nav a.router-link-exact-active {
  color: #42b983;
}
</style>
