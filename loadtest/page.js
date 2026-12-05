// ① 부하의 페이지 시나리오. 요청은 Nginx → web(Next 렌더링) → api:8080으로 가서 web CPU까지 잰다.
// 비율: 검색 40 / 상세 30 / 메인 20 / 성분별 탐색 10
import { get, loadIngredients, options as stage, pick, q, randomId, INGREDIENT_QUERIES, TEXT_QUERIES } from './lib.js';

export const options = stage(__ENV.P95 || 500);

// 검색 주소. 기본은 검색어 28개(가짓수 28)다. 프론트 feat/search-page-cache(PR #31)가 머지되면 web이 검색 응답을 캐시하므로(getSearch)
// 그 뒤로는 그대로 재면 거의 전부 캐시에 걸린다.
// SEARCH_POOL=wide는 같은 검색어에 정렬·페이지(0~4)를 섞어 가짓수를 318로 늘린다(28×관련도·최신순×5 + 성분 10×함량순×5 − 빈 쪽 12).
// 성분·브랜드 이름으로 넓히지 않은 이유: 그 검색은 기존 28개보다 가벼워(로컬 API 중앙값 7ms 대 21ms) 캐시 효과와 부하 차이가 섞인다.
// ponytail: 가짓수 안에서 고르게 뽑는다. 실제 검색은 몇 개에 몰리므로 운영 검색어 기록이 쌓이면 그 분포로 바꾼다
const POOL = __ENV.SEARCH_POOL || 'default';
// 오타(Wide 등)가 말없이 기본으로 떨어지면 기본으로 잰 결과가 wide로 기록된다
if (POOL !== 'default' && POOL !== 'wide') throw new Error(`SEARCH_POOL은 wide만 받는다: ${POOL}`);
// 결과가 5쪽(120건)에 못 미치는 검색어의 쪽 수(로컬 2026-12-06: 센트룸 64건, 크릴오일 12건). 빈 쪽은 카드 없이 가볍게 그려져 뺀다
const PAGES = { 센트룸: 3, 크릴오일: 1 };
const TERMS = [...INGREDIENT_QUERIES, ...TEXT_QUERIES];
const SEARCHES = POOL === 'wide'
  ? TERMS.flatMap((t) => [...Array(PAGES[t] || 5).keys()].flatMap((p) =>
    ['relevance', 'latest', ...(INGREDIENT_QUERIES.includes(t) ? ['amount'] : [])].map((s) => `q=${q(t)}&sort=${s}&page=${p}`)))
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
