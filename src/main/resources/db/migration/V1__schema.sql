-- 첫 배포 전까지는 이 파일을 고쳐 쓴다. 배포한 뒤에는 V2, V3... 을 더한다.
-- 시각 칸에는 DB 기본값을 두지 않는다. 애플리케이션이 한국 시간으로 넣는다.

create table member (
    user_id           bigint       not null auto_increment,
    email             varchar(100),
    password          varchar(255),
    nickname          varchar(50)  not null,
    provider          varchar(20),
    provider_id       varchar(100),
    profile_image_url varchar(500),
    role              varchar(20)  not null,
    is_active         bit(1)       not null,
    withdrawn_at      datetime(6),
    created_at        datetime(6)  not null,
    updated_at        datetime(6)  not null,
    primary key (user_id),
    constraint uk_member_email unique (email),
    constraint uk_member_nickname unique (nickname),
    constraint uk_member_provider unique (provider, provider_id)
) engine = InnoDB default charset = utf8mb4;

create table category (
    id   bigint       not null auto_increment,
    name varchar(100) not null,
    primary key (id)
) engine = InnoDB default charset = utf8mb4;

create table hashtag (
    id          bigint       not null auto_increment,
    name        varchar(255) not null,
    usage_count bigint       not null,
    created_at  datetime(6)  not null,
    updated_at  datetime(6)  not null,
    primary key (id),
    constraint uk_hashtag_name unique (name)
) engine = InnoDB default charset = utf8mb4;

create table pack (
    id             bigint       not null auto_increment,
    member_id      bigint       not null,
    category_id    bigint       not null,
    name           varchar(100) not null,
    description    varchar(200),
    main_image_url varchar(1000),
    like_count     integer      not null,
    bookmark_count integer      not null,
    comment_count  integer      not null,
    review_count   integer      not null,
    created_at     datetime(6)  not null,
    updated_at     datetime(6)  not null,
    deleted_at     datetime(6),
    primary key (id),
    constraint fk_pack_member foreign key (member_id) references member (user_id),
    constraint fk_pack_category foreign key (category_id) references category (id)
) engine = InnoDB default charset = utf8mb4;

create table pack_item (
    id          bigint        not null auto_increment,
    pack_id     bigint        not null,
    name        varchar(200)  not null,
    link_url    varchar(1000) not null,
    price       integer       not null,
    primary key (id),
    constraint fk_pack_item_pack foreign key (pack_id) references pack (id) on delete cascade
) engine = InnoDB default charset = utf8mb4;

create table pack_hashtag (
    id         bigint  not null auto_increment,
    pack_id    bigint  not null,
    hashtag_id bigint  not null,
    tag_order  integer not null,
    primary key (id),
    constraint uk_pack_hashtag unique (pack_id, hashtag_id),
    constraint fk_pack_hashtag_pack foreign key (pack_id) references pack (id) on delete cascade,
    constraint fk_pack_hashtag_hashtag foreign key (hashtag_id) references hashtag (id)
) engine = InnoDB default charset = utf8mb4;

create table pack_like (
    id         bigint      not null auto_increment,
    pack_id    bigint      not null,
    member_id  bigint      not null,
    created_at datetime(6) not null,
    primary key (id),
    constraint uk_pack_like_member unique (pack_id, member_id),
    constraint fk_pack_like_pack foreign key (pack_id) references pack (id) on delete cascade,
    constraint fk_pack_like_member foreign key (member_id) references member (user_id)
) engine = InnoDB default charset = utf8mb4;

create table pack_bookmark (
    id         bigint      not null auto_increment,
    pack_id    bigint      not null,
    member_id  bigint      not null,
    created_at datetime(6) not null,
    primary key (id),
    constraint uk_pack_bookmark_member unique (pack_id, member_id),
    constraint fk_pack_bookmark_pack foreign key (pack_id) references pack (id) on delete cascade,
    constraint fk_pack_bookmark_member foreign key (member_id) references member (user_id)
) engine = InnoDB default charset = utf8mb4;

create table pack_comment (
    id         bigint       not null auto_increment,
    pack_id    bigint       not null,
    author_id  bigint       not null,
    parent_id  bigint,
    content    varchar(500) not null,
    depth      integer      not null,
    like_count integer      not null,
    is_deleted bit(1)       not null,
    deleted_at datetime(6),
    created_at datetime(6)  not null,
    updated_at datetime(6)  not null,
    primary key (id),
    constraint fk_pack_comment_pack foreign key (pack_id) references pack (id) on delete cascade,
    constraint fk_pack_comment_author foreign key (author_id) references member (user_id),
    constraint fk_pack_comment_parent foreign key (parent_id) references pack_comment (id) on delete cascade
) engine = InnoDB default charset = utf8mb4;

create table pack_comment_like (
    id         bigint      not null auto_increment,
    comment_id bigint      not null,
    member_id  bigint      not null,
    created_at datetime(6) not null,
    primary key (id),
    constraint uk_pack_comment_like_member unique (comment_id, member_id),
    constraint fk_pack_comment_like_comment foreign key (comment_id) references pack_comment (id) on delete cascade,
    constraint fk_pack_comment_like_member foreign key (member_id) references member (user_id)
) engine = InnoDB default charset = utf8mb4;

create table feed (
    id             bigint       not null auto_increment,
    member_id      bigint       not null,
    category_id    bigint       not null,
    description    varchar(2000),
    image_url      varchar(500) not null,
    like_count     bigint       not null,
    bookmark_count bigint       not null,
    comment_count  bigint       not null,
    created_at     datetime(6)  not null,
    updated_at     datetime(6)  not null,
    primary key (id),
    constraint fk_feed_member foreign key (member_id) references member (user_id),
    constraint fk_feed_category foreign key (category_id) references category (id)
) engine = InnoDB default charset = utf8mb4;

create table feed_hashtag (
    id         bigint  not null auto_increment,
    feed_id    bigint  not null,
    hashtag_id bigint  not null,
    tag_order  integer not null,
    primary key (id),
    constraint uk_feed_hashtag unique (feed_id, hashtag_id),
    constraint fk_feed_hashtag_feed foreign key (feed_id) references feed (id) on delete cascade,
    constraint fk_feed_hashtag_hashtag foreign key (hashtag_id) references hashtag (id)
) engine = InnoDB default charset = utf8mb4;

create table feed_like (
    id         bigint      not null auto_increment,
    feed_id    bigint      not null,
    member_id  bigint      not null,
    created_at datetime(6) not null,
    primary key (id),
    constraint uk_feed_like_member unique (feed_id, member_id),
    constraint fk_feed_like_feed foreign key (feed_id) references feed (id) on delete cascade,
    constraint fk_feed_like_member foreign key (member_id) references member (user_id)
) engine = InnoDB default charset = utf8mb4;
