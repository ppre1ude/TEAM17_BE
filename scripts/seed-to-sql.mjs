// 프론트엔드 목 시드(seed.json)를 읽어 처음 데이터 SQL 을 찍는다.
//   node scripts/seed-to-sql.mjs C:/TEAM17_FE/src/mocks/fixtures/seed.json > src/main/resources/db/migration/V2__seed.sql
// 첫 배포 뒤에는 다시 만들지 않는다. 이미 적용된 V2 가 바뀌면 Flyway 가 서버를 띄우지 않는다. 바뀐 값은 V3 로 넣는다.
// 넣는 것: 취미, 운영 계정(1번)과 데모 계정(2번), 팩과 품목, 팩의 해시태그.
// 넣지 않는 것: 시드의 회원, 후기, 댓글, 좋아요, 저장.
import { readFileSync } from 'node:fs';

const seed = JSON.parse(readFileSync(process.argv[2], 'utf8'));
const packs = seed.packs;

const q = (s) => `'${String(s).replace(/\\/g, '\\\\').replace(/'/g, "''")}'`;
const time = (iso) => q(iso.replace('T', ' '));
const insert = (table, columns, rows) =>
  `insert into ${table} (${columns}) values\n${rows.map((r) => `    (${r.join(', ')})`).join(',\n')};\n`;

// 회원과 해시태그의 만든 시각은 시드에서 가장 이른 팩 작성 시각으로 둔다.
const first = time(packs.map((p) => p.createdAt).sort()[0]);

const tags = new Map(); // id → { name, 쓰는 팩 수 }
for (const pack of packs) {
  for (const tag of pack.hashtags) {
    const seen = tags.get(tag.id) ?? { name: tag.hashtagName, count: 0 };
    seen.count += 1;
    tags.set(tag.id, seen);
  }
}

const out = [
  '-- scripts/seed-to-sql.mjs 가 프론트엔드 목 시드(seed.json)에서 만든 파일이다. 직접 고치지 않는다.',
  '-- 운영 계정의 이메일과 비밀번호는 여기 없다. 서버가 뜰 때 설정값(ADMIN_EMAIL, ADMIN_PASSWORD)으로 넣는다.',
  '',
  insert('category', 'id, name', seed.categories.map((c) => [c.id, q(c.name)])),
  insert('member', 'user_id, nickname, provider, role, is_active, created_at, updated_at', [
    [1, q('장비빨'), q('EMAIL'), q('ADMIN'), 'true', first, first],
    [2, q('데모 계정'), q('DEMO'), q('USER'), 'true', first, first],
  ]),
  insert(
    'hashtag',
    'id, name, usage_count, created_at, updated_at',
    [...tags].sort(([a], [b]) => a - b).map(([id, t]) => [id, q(t.name), t.count, first, first]),
  ),
  insert(
    'pack',
    'id, member_id, category_id, name, description, like_count, bookmark_count, comment_count, review_count, created_at, updated_at',
    packs.map((p) => [p.id, 1, p.categoryId, q(p.name), q(p.description), 0, 0, 0, 0, time(p.createdAt), time(p.updatedAt)]),
  ),
  insert(
    'pack_item',
    'pack_id, name, link_url, price',
    packs.flatMap((p) => p.items.map((i) => [p.id, q(i.name), q(i.linkUrl), i.price])),
  ),
  insert(
    'pack_hashtag',
    'pack_id, hashtag_id, tag_order',
    packs.flatMap((p) => p.hashtags.map((t, order) => [p.id, t.id, order])),
  ),
];
process.stdout.write(out.join('\n'));
