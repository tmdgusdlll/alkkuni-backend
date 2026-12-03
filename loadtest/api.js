// ① 부하·② 스트레스·③ 배치 동시 실행에 쓰는 API 시나리오. 요청은 Nginx → api로 간다.
// 비율: 검색 50(관련도 70%·함량순 30%) / 상세 25 / explore 10(메인 카드 반·성분 함량순 반) / compare 5 / 기타 10
import { get, loadIngredients, options as stage, pick, q, randomId, INGREDIENT_QUERIES, TEXT_QUERIES } from './lib.js';

export const options = stage(__ENV.P95 || 500);

export function setup() {
  return loadIngredients();
}

export default function (ing) {
  const r = Math.random();
  if (r < 0.5) {
    if (Math.random() < 0.3) get(`/api/products?q=${q(pick(INGREDIENT_QUERIES))}&sort=amount`, 'search-amount');
    else get(`/api/products?q=${q(pick([...INGREDIENT_QUERIES, ...TEXT_QUERIES]))}`, 'search');
  } else if (r < 0.75) {
    get(`/api/products/${randomId()}`, 'detail');
  } else if (r < 0.85) {
    if (Math.random() < 0.5) get(`/api/products/explore?ingredient=${pick(ing.mainCard)}&size=18&onSale=true`, 'explore-main');
    else get(`/api/products/explore?ingredient=${pick(ing.all)}&sort=amount`, 'explore-amount');
  } else if (r < 0.9) {
    // 같은 id가 겹치면 400이라 서로 다른 3개를 고른다
    const ids = new Set();
    while (ids.size < 3) ids.add(randomId());
    get(`/api/products/compare?ids=${[...ids].join(',')}`, 'compare');
  } else {
    get(pick(['/api/categories', '/api/ingredients', '/api/brands', '/api/stats', '/api/news']), 'etc');
  }
}
