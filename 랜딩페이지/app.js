const stores = {
  google: 'https://play.google.com/store/apps/details?id=kr.ttwijang.app',
  apple: 'https://apps.apple.com/kr/app/%EB%9B%B0%EC%9E%A5-%ED%92%8B%EC%82%B4-%EB%A6%AC%EA%B7%B8-%EB%A7%A4%EC%B9%98/id6817580710'
};
document.querySelectorAll('[data-store]').forEach(link => {
  link.href = stores[link.dataset.store];
  link.setAttribute('aria-label', `${link.dataset.store === 'google' ? 'Google Play' : 'App Store'}에서 뛰장 다운로드 (새 창)`);
});
const features = {
  league: { image: 'standings.png', alt: '월별 팀 순위와 승점, 승무패, 득실차를 보여주는 뛰장 리그 현황', caption: '우리 팀의 오늘을 확인하는 리그 현황', word: 'OUR<br>LEAGUE.' },
  match: { image: 'matches.png', alt: '날짜별 경기 시간, 구장과 모집 정보를 보여주는 뛰장 매치 일정', caption: '내 일정에 맞는 다음 경기를 찾아보세요', word: 'NEXT<br>MATCH.' },
  team: { image: 'community.png', alt: '상대 팀과 경기 결과가 모이는 뛰장 팀 커뮤니티', caption: '함께 쌓아가는 우리 팀의 경기 기록', word: 'ONE<br>TEAM.' }
};
const tabs = [...document.querySelectorAll('[data-feature]')];
function selectFeature(tab) {
  const feature = features[tab.dataset.feature];
  tabs.forEach(item => {
    const active = item === tab;
    item.classList.toggle('active', active);
    item.setAttribute('aria-selected', String(active));
    item.tabIndex = active ? 0 : -1;
    item.querySelector('.tab-plus').textContent = active ? '−' : '+';
  });
  const image = document.querySelector('#feature-image');
  image.src = `assets/${feature.image}`;
  image.alt = feature.alt;
  document.querySelector('#feature-caption').textContent = feature.caption;
  document.querySelector('.stage-word').innerHTML = feature.word;
  document.querySelector('#feature-panel').setAttribute('aria-labelledby', tab.id);
}
tabs.forEach((tab, index) => {
  tab.addEventListener('click', () => selectFeature(tab));
  tab.addEventListener('keydown', event => {
    let next;
    if (event.key === 'ArrowDown') next = (index + 1) % tabs.length;
    if (event.key === 'ArrowUp') next = (index + tabs.length - 1) % tabs.length;
    if (event.key === 'Home') next = 0;
    if (event.key === 'End') next = tabs.length - 1;
    if (next !== undefined) { event.preventDefault(); selectFeature(tabs[next]); tabs[next].focus(); }
  });
});
const dialog = document.querySelector('#image-dialog');
let imageOpener;
document.querySelectorAll('[data-image]').forEach(button => {
  button.setAttribute('aria-label', `${button.dataset.title} 이미지 크게 보기`);
  button.addEventListener('click', () => {
    imageOpener = button;
    document.querySelector('#dialog-title').textContent = button.dataset.title;
    const image = document.querySelector('#dialog-image');
    image.src = `assets/${button.dataset.image}`;
    image.alt = button.querySelector('img').alt;
    dialog.showModal();
    document.body.classList.add('dialog-open');
  });
});
document.querySelector('.dialog-close').addEventListener('click', () => dialog.close());
dialog.addEventListener('click', event => {
  if (event.target !== dialog) return;
  const rect = dialog.getBoundingClientRect();
  if (event.clientX < rect.left || event.clientX > rect.right || event.clientY < rect.top || event.clientY > rect.bottom) dialog.close();
});
dialog.addEventListener('close', () => { document.body.classList.remove('dialog-open'); imageOpener?.focus(); });
document.querySelector('#year').textContent = new Date().getFullYear();
