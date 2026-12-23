-- Từ giai đoạn 2, ví chỉ hoạt động sau khi liên kết tài khoản ngân hàng chính chủ.
ALTER TABLE id_users DROP CONSTRAINT id_users_status_ck;
ALTER TABLE id_users ADD CONSTRAINT id_users_status_ck
  CHECK (status IN ('PENDING_EMAIL','PENDING_KYC','PENDING_PIN','PENDING_LINK','ACTIVE','LOCKED'));

CREATE SEQUENCE bk_linked_accounts_seq START WITH 1 INCREMENT BY 1;

-- Token của ngân hàng cho phép trừ tiền khách nên được mã hóa; số tài khoản chỉ lưu dạng che và dạng băm.
CREATE TABLE bk_linked_accounts (
  id             NUMBER(19)                  NOT NULL,
  user_id        NUMBER(19)                  NOT NULL,
  bank_code      VARCHAR2(10 CHAR)           NOT NULL,
  bank_name      VARCHAR2(100 CHAR)          NOT NULL,
  account_masked VARCHAR2(20 CHAR)           NOT NULL,
  account_hash   VARCHAR2(64 CHAR)           NOT NULL,
  link_token_enc VARCHAR2(300 CHAR)          NOT NULL,
  status         VARCHAR2(10 CHAR)           DEFAULT 'ACTIVE' NOT NULL,
  created_at     TIMESTAMP(6) WITH TIME ZONE NOT NULL,
  CONSTRAINT bk_linked_accounts_pk PRIMARY KEY (id),
  CONSTRAINT bk_linked_accounts_status_ck CHECK (status IN ('ACTIVE','REPLACED'))
);
-- Mỗi ví một ngân hàng, mỗi tài khoản ngân hàng một ví.
CREATE UNIQUE INDEX bk_linked_accounts_user_uk ON bk_linked_accounts (CASE WHEN status = 'ACTIVE' THEN user_id END);
CREATE UNIQUE INDEX bk_linked_accounts_acc_uk ON bk_linked_accounts (CASE WHEN status = 'ACTIVE' THEN account_hash END);

CREATE TABLE bk_link_requests (
  id             VARCHAR2(36 CHAR)           NOT NULL,
  user_id        NUMBER(19)                  NOT NULL,
  bank_link_id   VARCHAR2(100 CHAR)          NOT NULL,
  bank_code      VARCHAR2(10 CHAR)           NOT NULL,
  bank_name      VARCHAR2(100 CHAR)          NOT NULL,
  account_masked VARCHAR2(20 CHAR)           NOT NULL,
  account_hash   VARCHAR2(64 CHAR)           NOT NULL,
  created_at     TIMESTAMP(6) WITH TIME ZONE NOT NULL,
  CONSTRAINT bk_link_requests_pk PRIMARY KEY (id)
);

CREATE TABLE bk_requests (
  reference         VARCHAR2(30 CHAR)           NOT NULL,
  kind              VARCHAR2(10 CHAR)           NOT NULL,
  user_id           NUMBER(19)                  NOT NULL,
  linked_account_id NUMBER(19)                  NOT NULL,
  amount            NUMBER(19)                  NOT NULL,
  status            VARCHAR2(12 CHAR)           DEFAULT 'PENDING' NOT NULL,
  reason            VARCHAR2(40 CHAR),
  attempts          NUMBER(10)                  DEFAULT 0 NOT NULL,
  next_attempt_at   TIMESTAMP(6) WITH TIME ZONE NOT NULL,
  created_at        TIMESTAMP(6) WITH TIME ZONE NOT NULL,
  completed_at      TIMESTAMP(6) WITH TIME ZONE,
  reconciled_at     TIMESTAMP(6) WITH TIME ZONE,
  CONSTRAINT bk_requests_pk PRIMARY KEY (reference),
  CONSTRAINT bk_requests_account_fk FOREIGN KEY (linked_account_id) REFERENCES bk_linked_accounts (id),
  CONSTRAINT bk_requests_kind_ck CHECK (kind IN ('TOP_UP','WITHDRAWAL')),
  CONSTRAINT bk_requests_status_ck CHECK (status IN ('PENDING','SUCCEEDED','FAILED','NEEDS_REVIEW'))
);
CREATE INDEX bk_requests_due_ix ON bk_requests (status, next_attempt_at);
CREATE INDEX bk_requests_account_ix ON bk_requests (linked_account_id);

-- Khóa chính event_id chặn webhook trùng.
CREATE TABLE bk_webhooks (
  event_id    VARCHAR2(100 CHAR)          NOT NULL,
  reference   VARCHAR2(40 CHAR)           NOT NULL,
  body        VARCHAR2(2000 CHAR)         NOT NULL,
  received_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
  CONSTRAINT bk_webhooks_pk PRIMARY KEY (event_id)
);

-- Nạp và rút có một bên là ngân hàng: không có người dùng, chỉ có tên ngân hàng và số tài khoản đã che.
ALTER TABLE pm_transactions MODIFY (sender_id NULL, receiver_id NULL);
ALTER TABLE pm_transactions ADD (failure_reason VARCHAR2(200 CHAR));
ALTER TABLE pm_transactions RENAME COLUMN sender_phone TO sender_account;
ALTER TABLE pm_transactions RENAME COLUMN receiver_phone TO receiver_account;
ALTER TABLE pm_transactions MODIFY (sender_account VARCHAR2(20 CHAR), receiver_account VARCHAR2(20 CHAR));

-- rate_bps: phần vạn (100 = 1%).
CREATE TABLE pm_fee_rules (
  type       VARCHAR2(20 CHAR) NOT NULL,
  fixed_fee  NUMBER(19)        NOT NULL,
  rate_bps   NUMBER(5)         NOT NULL,
  CONSTRAINT pm_fee_rules_pk PRIMARY KEY (type),
  CONSTRAINT pm_fee_rules_ck CHECK (fixed_fee >= 0 AND rate_bps BETWEEN 0 AND 10000)
);
INSERT INTO pm_fee_rules (type, fixed_fee, rate_bps) VALUES ('TRANSFER', 0, 0);
INSERT INTO pm_fee_rules (type, fixed_fee, rate_bps) VALUES ('TOP_UP', 0, 0);
INSERT INTO pm_fee_rules (type, fixed_fee, rate_bps) VALUES ('WITHDRAWAL', 3000, 0);
INSERT INTO pm_fee_rules (type, fixed_fee, rate_bps) VALUES ('QR_PAYMENT', 0, 100);

-- Số dư tài khoản hệ thống chốt cuối ngày, để không phải cộng lại toàn bộ sổ.
CREATE TABLE lg_daily_balances (
  account_id   NUMBER(19) NOT NULL,
  balance_date DATE       NOT NULL,
  balance      NUMBER(19) NOT NULL,
  CONSTRAINT lg_daily_balances_pk PRIMARY KEY (account_id, balance_date),
  CONSTRAINT lg_daily_balances_account_fk FOREIGN KEY (account_id) REFERENCES lg_accounts (id)
);
CREATE INDEX lg_journals_posted_ix ON lg_journals (posted_at);

CREATE SEQUENCE rc_runs_seq START WITH 1 INCREMENT BY 1;
CREATE TABLE rc_runs (
  id                  NUMBER(19)                  NOT NULL,
  statement_date      DATE                        NOT NULL,
  status              VARCHAR2(10 CHAR)           NOT NULL,
  started_at          TIMESTAMP(6) WITH TIME ZONE NOT NULL,
  finished_at         TIMESTAMP(6) WITH TIME ZONE,
  line_count          NUMBER(10),
  matched_count       NUMBER(10),
  auto_settled_count  NUMBER(10),
  mismatch_count      NUMBER(10),
  unbalanced_journals NUMBER(10),
  drifted_wallets     NUMBER(10),
  bank_balance        NUMBER(19),
  wallet_total        NUMBER(19),
  CONSTRAINT rc_runs_pk PRIMARY KEY (id),
  CONSTRAINT rc_runs_status_ck CHECK (status IN ('RUNNING','DONE','FAILED'))
);

-- Giữ nguyên từng dòng sao kê gốc để kiểm lại.
CREATE TABLE rc_statement_lines (
  run_id  NUMBER(19)          NOT NULL,
  line_no NUMBER(10)          NOT NULL,
  content VARCHAR2(500 CHAR)  NOT NULL,
  outcome VARCHAR2(20 CHAR)   NOT NULL,
  CONSTRAINT rc_statement_lines_pk PRIMARY KEY (run_id, line_no),
  CONSTRAINT rc_statement_lines_run_fk FOREIGN KEY (run_id) REFERENCES rc_runs (id)
);

CREATE SEQUENCE rc_mismatches_seq START WITH 1 INCREMENT BY 1;
CREATE TABLE rc_mismatches (
  id             NUMBER(19)                  NOT NULL,
  run_id         NUMBER(19)                  NOT NULL,
  reference      VARCHAR2(40 CHAR)           NOT NULL,
  kind           VARCHAR2(20 CHAR)           NOT NULL,
  status         VARCHAR2(10 CHAR)           NOT NULL,
  bank_amount    NUMBER(19),
  payhub_amount  NUMBER(19),
  created_at     TIMESTAMP(6) WITH TIME ZONE NOT NULL,
  resolved_at    TIMESTAMP(6) WITH TIME ZONE,
  resolution     VARCHAR2(500 CHAR),
  CONSTRAINT rc_mismatches_pk PRIMARY KEY (id),
  CONSTRAINT rc_mismatches_run_fk FOREIGN KEY (run_id) REFERENCES rc_runs (id),
  CONSTRAINT rc_mismatches_reference_uk UNIQUE (reference, kind),
  CONSTRAINT rc_mismatches_kind_ck CHECK (kind IN ('BANK_ONLY','PAYHUB_ONLY','AMOUNT_DIFF','DUPLICATE_LINE')),
  CONSTRAINT rc_mismatches_status_ck CHECK (status IN ('WAITING','OPEN','RESOLVED'))
);
-- Một ngày chỉ có một lần đối soát đang chạy, kể cả khi có nhiều bản backend.
CREATE UNIQUE INDEX rc_runs_running_uk ON rc_runs (CASE WHEN status = 'RUNNING' THEN statement_date END);
CREATE INDEX rc_mismatches_run_ix ON rc_mismatches (run_id);

GRANT SELECT ON bk_linked_accounts_seq TO ${app_user};
GRANT SELECT ON rc_runs_seq TO ${app_user};
GRANT SELECT ON rc_mismatches_seq TO ${app_user};
GRANT SELECT, INSERT, UPDATE ON bk_linked_accounts TO ${app_user};
GRANT SELECT, INSERT, DELETE ON bk_link_requests TO ${app_user};
GRANT SELECT, INSERT, UPDATE ON bk_requests TO ${app_user};
GRANT SELECT, INSERT ON bk_webhooks TO ${app_user};
GRANT SELECT, UPDATE ON pm_fee_rules TO ${app_user};
GRANT SELECT, INSERT ON lg_daily_balances TO ${app_user};
GRANT SELECT, INSERT, UPDATE ON rc_runs TO ${app_user};
GRANT SELECT, INSERT ON rc_statement_lines TO ${app_user};
GRANT SELECT, INSERT, UPDATE ON rc_mismatches TO ${app_user};
