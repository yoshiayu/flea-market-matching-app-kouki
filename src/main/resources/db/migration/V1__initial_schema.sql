-- 新規DB用マイグレーション。既存テーブルをDROPしない。
CREATE TABLE users (
    id BIGSERIAL PRIMARY KEY, name VARCHAR(50) NOT NULL, email VARCHAR(255) NOT NULL UNIQUE,
    password VARCHAR(255) NOT NULL, role VARCHAR(20) NOT NULL CHECK(role IN ('USER','ADMIN')),
    enabled BOOLEAN NOT NULL DEFAULT TRUE, banned BOOLEAN NOT NULL DEFAULT FALSE,
    ban_reason TEXT, banned_at TIMESTAMP, banned_by_admin_id BIGINT REFERENCES users(id),
    stripe_account_id VARCHAR(128) UNIQUE, stripe_connect_key VARCHAR(36) UNIQUE, stripe_connect_started_at TIMESTAMP
);
CREATE UNIQUE INDEX ux_users_email_lower ON users(lower(email));
CREATE TABLE category (
    id BIGSERIAL PRIMARY KEY, name VARCHAR(50) NOT NULL UNIQUE
);
CREATE TABLE item (
    id BIGSERIAL PRIMARY KEY, user_id BIGINT NOT NULL REFERENCES users(id),
    name VARCHAR(255) NOT NULL, description TEXT, price NUMERIC(10,0) NOT NULL CHECK(price >= 100 AND price <= 9999999),
    category_id BIGINT REFERENCES category(id),
    status VARCHAR(20) NOT NULL DEFAULT '出品中' CHECK(status IN ('出品中','決済待ち','売却済','取り下げ')),
    image_url TEXT, created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE app_order (
    id BIGSERIAL PRIMARY KEY, item_id BIGINT NOT NULL REFERENCES item(id), buyer_id BIGINT NOT NULL REFERENCES users(id),
    price NUMERIC(10,0) NOT NULL CHECK(price >= 100),
    status VARCHAR(20) NOT NULL DEFAULT '決済待ち' CHECK(status IN ('決済待ち','購入済','発送済','受取済','キャンセル済')),
    payment_intent_id VARCHAR(128) UNIQUE, checkout_session_id VARCHAR(128) UNIQUE,
    checkout_key VARCHAR(36) NOT NULL UNIQUE, destination_account_id VARCHAR(128) NOT NULL,
    application_fee BIGINT NOT NULL CHECK(application_fee >= 0 AND application_fee < price),
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP, paid_at TIMESTAMP
);
-- 一つの商品につき、有効な注文は一つ。失効した注文は履歴に残す。
CREATE UNIQUE INDEX ux_order_active_item ON app_order(item_id) WHERE status <> 'キャンセル済';
CREATE TABLE chat (
    id BIGSERIAL PRIMARY KEY, item_id BIGINT NOT NULL REFERENCES item(id),
    sender_id BIGINT NOT NULL REFERENCES users(id), message TEXT NOT NULL, created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE favorite_item (
    id BIGSERIAL PRIMARY KEY, user_id BIGINT NOT NULL REFERENCES users(id),
    item_id BIGINT NOT NULL REFERENCES item(id), created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE(user_id, item_id)
);
CREATE TABLE review (
    id BIGSERIAL PRIMARY KEY, order_id BIGINT NOT NULL UNIQUE REFERENCES app_order(id),
    reviewer_id BIGINT NOT NULL REFERENCES users(id), seller_id BIGINT NOT NULL REFERENCES users(id),
    item_id BIGINT NOT NULL REFERENCES item(id), rating INT NOT NULL CHECK(rating BETWEEN 1 AND 5),
    comment TEXT, created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE user_complaint (
    id BIGSERIAL PRIMARY KEY, reported_user_id BIGINT NOT NULL REFERENCES users(id),
    reporter_user_id BIGINT NOT NULL REFERENCES users(id), reason TEXT NOT NULL, created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE notification (
    id BIGSERIAL PRIMARY KEY, recipient_id BIGINT NOT NULL REFERENCES users(id), message VARCHAR(300) NOT NULL,
    is_read BOOLEAN NOT NULL DEFAULT FALSE, created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_item_status ON item(status, id);
CREATE INDEX idx_item_seller ON item(user_id);
CREATE INDEX idx_item_category ON item(category_id);
CREATE INDEX idx_order_buyer ON app_order(buyer_id);
CREATE INDEX idx_chat_item_time ON chat(item_id, created_at);
CREATE INDEX idx_review_seller ON review(seller_id);
CREATE INDEX idx_complaint_reported ON user_complaint(reported_user_id);
CREATE INDEX idx_notification_recipient ON notification(recipient_id, created_at);
INSERT INTO category(name) VALUES ('本'),('家電'),('ファッション'),('おもちゃ'),('文房具');
