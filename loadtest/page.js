// ① 부하의 페이지 시나리오. 요청은 Nginx → web(Next 렌더링) → api:8080으로 가서 web CPU까지 잰다.
// 비율: 검색 40 / 상세 30 / 메인 20 / 성분별 탐색 10
import { get, loadIngredients, options as stage, pick, q, randomId, INGREDIENT_QUERIES, TEXT_QUERIES } from './lib.js';

export const options = stage(__ENV.P95 || 500);

// 검색 주소. 기본은 검색어 28개(가짓수 28)다. web이 검색 응답을 몇 분 캐시하므로(프론트 getSearch) 그대로 재면 거의 전부 캐시에 걸린다.
// SEARCH_POOL=wide는 같은 검색어에 정렬·페이지(0~4)를 섞어 가짓수를 330으로 늘린다(28×관련도·최신순×5 + 성분 10×함량순×5).
// 성분·브랜드 이름으로 넓히지 않은 이유: 그 검색은 기존 28개보다 가벼워(로컬 API 중앙값 7ms 대 21ms) 캐시 효과와 부하 차이가 섞인다.
// ponytail: 가짓수 안에서 고르게 뽑는다. 실제 검색은 몇 개에 몰리므로 운영 검색어 기록이 쌓이면 그 분포로 바꾼다
const TERMS = [...INGREDIENT_QUERIES, ...TEXT_QUERIES];
const SEARCHES = __ENV.SEARCH_POOL === 'wide'
  ? [0, 1, 2, 3, 4].flatMap((p) => [
    ...TERMS.flatMap((t) => ['relevance', 'latest'].map((s) => `q=${q(t)}&sort=${s}&page=${p}`)),
    ...INGREDIENT_QUERIES.map((t) => `q=${q(t)}&sort=amount&page=${p}`),
  ])
  : TERMS.map((t) => `q=${q(t)}`);

export function setup() {
  return loadIngredients();
}

export default function (ing) {
  const r = Math.random();
  if (r < 0.4) get(`/search?${pick(SEARCHES)}`, 'page-search');
  else if (r < 0.7) get(`/products/${randomId()}`, 'page-detail');
  else if (r < 0.9) get('/', 'page-main');
  else get(`/explore?ingredient=${pick(ing.all)}`, 'page-explore');
}
