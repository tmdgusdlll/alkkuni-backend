// 세 시나리오 공통. 노션 "부하 테스트 계획" 하루 진행판(2026-12-03).
import http from 'k6/http';
import { check } from 'k6';

// 대상 EC2 Nginx(80). CloudFront를 거치지 않는다.
export const BASE = __ENV.BASE_URL || 'http://localhost';
// 제품 id는 1..MAX_ID로 빈 곳이 없다(2026-12-03 운영 복원본: count = max(id) = 46,735). 다르면 -e MAX_ID로 넘긴다.
export const MAX_ID = Number(__ENV.MAX_ID || 46735);

// 성분 이름 검색. 함량순(sort=amount)은 성분 이름 검색에서만 200이다.
export const INGREDIENT_QUERIES = ['아연', '루테인', '엽산', '칼슘', '마그네슘', '비오틴', '셀레늄', '비타민 C', '비타민 D', '철'];
// 일반 검색(제품명·브랜드·관심사). 2자 검색은 전체 스캔이 나는 느린 경우라 일부러 넣는다.
export const TEXT_QUERIES = ['홍삼', '유산균', '오메가3', '밀크씨슬', '콜라겐', '프로폴리스', '멀티비타민', '종합비타민',
  '눈건강', '관절', '센트룸', '종근당', '뉴트리원', '쏘팔메토', '코엔자임', '글루코사민', '크릴오일', '스피루리나'];
// 메인 카드 성분(프론트 app/page.tsx POPULAR). 메인 카드 요청은 ingredient=X&size=18&onSale=true다.
export const MAIN_CARD_INGREDIENTS = ['아연', '비타민 D', '비타민 B6', 'EPA와 DHA의 합', '루테인', '비타민 C'];

// "30s"·"5m"만 쓴다(run.sh)
const seconds = (d) => Number(d.slice(0, -1)) * (d.endsWith('m') ? 60 : 1);

export const pick =(arr) => arr[Math.floor(Math.random() * arr.length)];
export const randomId = () => 1 + Math.floor(Math.random() * MAX_ID);
export const q = (s) => encodeURIComponent(s);

// name 태그로 묶어 URL마다 지표가 갈라지지 않게 한다. 결과에서 엔드포인트별 p95를 본다.
export function get(path, name, params = {}) {
  const res = http.get(`${BASE}${path}`, { ...params, tags: { name } });
  check(res, { 'status 200': (r) => r.status === 200 });
  return res;
}

// 성분 이름 → id. setup에서 한 번만 부른다(요청 1건은 지표에 섞이지만 수천 건 중 하나라 무시한다).
export function loadIngredients() {
  const list = http.get(`${BASE}/api/ingredients`).json('data');
  const byName = Object.fromEntries(list.map((i) => [i.name, i.id]));
  const mainCard = MAIN_CARD_INGREDIENTS.map((n) => byName[n]).filter(Boolean);
  if (mainCard.length !== MAIN_CARD_INGREDIENTS.length) throw new Error(`메인 카드 성분 id를 못 찾음: ${mainCard}`);
  return { all: list.map((i) => i.id), mainCard };
}

// 단계 하나 = RATE(초당 요청)를 DURATION 동안 고정. 서버가 느려져도 보내는 속도는 그대로다.
// 서버가 못 받아 VU가 모자라면 dropped_iterations로 따로 잡힌다.
export function options(p95) {
  const rate = Number(__ENV.RATE || 1);
  const duration = __ENV.DURATION || '30s';
  const maxError = Number(__ENV.MAX_ERROR || 0.001);
  // 보내지 못한 요청도 오류와 같은 비율까지만 허용한다. 없으면 서버가 포화돼 요청이 덜 나가도 남은 요청만으로 통과가 난다.
  const planned = rate * seconds(duration);
  return {
    scenarios: {
      main: {
        executor: 'constant-arrival-rate',
        rate,
        timeUnit: '1s',
        duration,
        preAllocatedVUs: Math.max(5, rate * 2),
        // 상한 1000: 서버가 느려질 때 VU가 수천 개로 늘면 발생기(t4g.small)가 먼저 버티지 못한다. 넘친 요청은 dropped로 잡힌다
        maxVUs: Math.min(1000, Math.max(20, rate * 20)),
      },
    },
    thresholds: {
      http_req_duration: [`p(95)<${p95}`],
      http_req_failed: [`rate<${maxError}`],
      dropped_iterations: [`count<${Math.max(1, Math.floor(planned * maxError))}`],
    },
    summaryTrendStats: ['avg', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
  };
}
