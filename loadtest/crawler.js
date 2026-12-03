// ⑤ 수집기 시나리오. 서로 다른 상세 페이지를 한 번씩만 불러 web 서버 캐시가 모두 빗나가게 한다.
// UA는 Googlebot·Yeti 반반, 5%는 없는 id(Next가 200 + noindex로 답한다).
import exec from 'k6/execution';
import { get, options as stage, MAX_ID } from './lib.js';

export const options = stage(__ENV.P95 || 1000);

const UA = [
  'Mozilla/5.0 (compatible; Googlebot/2.1; +http://www.google.com/bot.html)',
  'Mozilla/5.0 (compatible; Yeti/1.1; +https://naver.me/spd)',
];
// 단계마다 k6를 새로 띄우므로 OFFSET(앞 단계까지 보낸 요청 수)을 run.sh가 넘겨 단계 사이에도 id가 겹치지 않게 한다.
const OFFSET = Number(__ENV.OFFSET || 0);
// MAX_ID와 서로소인 수를 곱해 1..MAX_ID를 섞은 순서로 한 번씩 돈다. 46,255 = 5×11×29²라 7919(소수)는 서로소다.
const STRIDE = 7919;
const gcd = (a, b) => (b ? gcd(b, a % b) : a);
if (gcd(STRIDE, MAX_ID) !== 1) throw new Error(`MAX_ID ${MAX_ID}가 7919의 배수라 id가 겹친다. STRIDE를 바꾼다`);

export default function () {
  const n = OFFSET + exec.scenario.iterationInTest;
  // 한 바퀴를 넘으면 앞에서 부른 id가 다시 나와 캐시에 걸린다. 조용히 섞이지 않게 멈춘다
  if (n >= MAX_ID) exec.test.abort(`요청 순번 ${n}이 MAX_ID ${MAX_ID}를 넘어 id가 겹친다. 단계 시간을 줄인다`);
  const id = Math.random() < 0.05 ? 9_000_000 + n : 1 + ((n * STRIDE) % MAX_ID);
  get(`/products/${id}`, 'crawl', { headers: { 'User-Agent': UA[n % 2] } });
}
