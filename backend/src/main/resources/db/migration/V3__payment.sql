CREATE SEQUENCE pm_transactions_seq START WITH 1 INCREMENT BY 50;

CREATE TABLE pm_transactions (
  id             NUMBER(19)                  NOT NULL,
  reference      VARCHAR2(30 CHAR)           NOT NULL,
  type           VARCHAR2(20 CHAR)           NOT NULL,
  status         VARCHAR2(20 CHAR)           NOT NULL,
  sender_id      NUMBER(19)                  NOT NULL,
  sender_name    VARCHAR2(100 CHAR)          NOT NULL,
  sender_phone   VARCHAR2(15 CHAR)           NOT NULL,
  receiver_id    NUMBER(19)                  NOT NULL,
  receiver_name  VARCHAR2(100 CHAR)          NOT NULL,
  receiver_phone VARCHAR2(15 CHAR)           NOT NULL,
  amount         NUMBER(19)                  NOT NULL,
  fee            NUMBER(19)                  DEFAULT 0 NOT NULL,
  note           VARCHAR2(200 CHAR),
  created_at     TIMESTAMP(6) WITH TIME ZONE NOT NULL,
  completed_at   TIMESTAMP(6) WITH TIME ZONE,
  CONSTRAINT pm_transactions_pk PRIMARY KEY (id),
  CONSTRAINT pm_transactions_reference_uk UNIQUE (reference),
  CONSTRAINT pm_transactions_amount_ck CHECK (amount > 0 AND fee >= 0),
  CONSTRAINT pm_transactions_status_ck CHECK (status IN ('PROCESSING','SUCCEEDED','FAILED','NEEDS_REVIEW'))
);
CREATE INDEX pm_transactions_sender_ix ON pm_transactions (sender_id, id);
CREATE INDEX pm_transactions_receiver_ix ON pm_transactions (receiver_id, id);

-- Khóa chính (user_id, idem_key) là thứ chặn trừ tiền hai lần.
CREATE TABLE pm_idempotency_keys (
  user_id         NUMBER(19)                  NOT NULL,
  idem_key        VARCHAR2(100 CHAR)          NOT NULL,
  request_hash    VARCHAR2(64 CHAR)           NOT NULL,
  transaction_ref VARCHAR2(30 CHAR)           NOT NULL,
  created_at      TIMESTAMP(6) WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
  CONSTRAINT pm_idempotency_keys_pk PRIMARY KEY (user_id, idem_key)
);

-- period: 'yyyy-MM' theo giờ Việt Nam.
CREATE TABLE pm_limit_usages (
  user_id     NUMBER(19)       NOT NULL,
  period      VARCHAR2(7 CHAR) NOT NULL,
  used_amount NUMBER(19)       NOT NULL,
  CONSTRAINT pm_limit_usages_pk PRIMARY KEY (user_id, period),
  CONSTRAINT pm_limit_usages_ck CHECK (used_amount >= 0)
);

GRANT SELECT ON pm_transactions_seq TO ${app_user};
GRANT SELECT, INSERT, UPDATE ON pm_transactions TO ${app_user};
GRANT SELECT, INSERT ON pm_idempotency_keys TO ${app_user};
GRANT SELECT, INSERT, UPDATE ON pm_limit_usages TO ${app_user};
