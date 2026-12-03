// ① 부하의 페이지 시나리오. 요청은 Nginx → web(Next 렌더링) → api:8080으로 가서 web CPU까지 잰다.
// 비율: 검색 40 / 상세 30 / 메인 20 / 성분별 탐색 10
import { get, loadIngredients, options as stage, pick, q, randomId, INGREDIENT_QUERIES, TEXT_QUERIES } from './lib.js';

export const options = stage(__ENV.P95 || 500);

export function setup() {
  return loadIngredients();
}

export default function (ing) {
  const r = Math.random();
  if (r < 0.4) get(`/search?q=${q(pick([...INGREDIENT_QUERIES, ...TEXT_QUERIES]))}`, 'page-search');
  else if (r < 0.7) get(`/products/${randomId()}`, 'page-detail');
  else if (r < 0.9) get('/', 'page-main');
  else get(`/explore?ingredient=${pick(ing.all)}`, 'page-explore');
}
