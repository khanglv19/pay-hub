-- Xác thực tăng cường: OTP cùng khuôn mặt (giả lập), gắn với đúng một giao dịch và chỉ dùng một lần.
CREATE TABLE id_step_ups (
  id          VARCHAR2(36 CHAR)           NOT NULL,
  user_id     NUMBER(19)                  NOT NULL,
  action      VARCHAR2(100 CHAR)          NOT NULL,
  created_at  TIMESTAMP(6) WITH TIME ZONE NOT NULL,
  verified_at TIMESTAMP(6) WITH TIME ZONE,
  used_at     TIMESTAMP(6) WITH TIME ZONE,
  CONSTRAINT id_step_ups_pk PRIMARY KEY (id),
  CONSTRAINT id_step_ups_user_fk FOREIGN KEY (user_id) REFERENCES id_users (id)
);
CREATE INDEX id_step_ups_user_ix ON id_step_ups (user_id);

CREATE TABLE id_devices (
  user_id     NUMBER(19)                  NOT NULL,
  device_hash VARCHAR2(64 CHAR)           NOT NULL,
  trusted_at  TIMESTAMP(6) WITH TIME ZONE NOT NULL,
  CONSTRAINT id_devices_pk PRIMARY KEY (user_id, device_hash),
  CONSTRAINT id_devices_user_fk FOREIGN KEY (user_id) REFERENCES id_users (id)
);

CREATE TABLE pm_merchants (
  user_id    NUMBER(19)                  NOT NULL,
  shop_name  VARCHAR2(60 CHAR)           NOT NULL,
  created_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
  CONSTRAINT pm_merchants_pk PRIMARY KEY (user_id)
);

-- Mã tĩnh: dán ở quầy, dùng mãi, khách tự nhập tiền. Mã động: có sẵn số tiền, trả một lần, hết hạn sau 15 phút.
CREATE TABLE pm_qr_codes (
  code        VARCHAR2(20 CHAR)           NOT NULL,
  merchant_id NUMBER(19)                  NOT NULL,
  amount      NUMBER(19),
  description VARCHAR2(100 CHAR),
  expires_at  TIMESTAMP(6) WITH TIME ZONE,
  paid_ref    VARCHAR2(30 CHAR),
  created_at  TIMESTAMP(6) WITH TIME ZONE NOT NULL,
  CONSTRAINT pm_qr_codes_pk PRIMARY KEY (code),
  CONSTRAINT pm_qr_codes_merchant_fk FOREIGN KEY (merchant_id) REFERENCES pm_merchants (user_id),
  CONSTRAINT pm_qr_codes_kind_ck CHECK (
    (amount IS NULL AND expires_at IS NULL AND paid_ref IS NULL) OR (amount > 0 AND expires_at IS NOT NULL))
);
CREATE INDEX pm_qr_codes_merchant_ix ON pm_qr_codes (merchant_id, created_at);
-- Mỗi cửa hàng có đúng một mã tĩnh.
CREATE UNIQUE INDEX pm_qr_codes_static_uk ON pm_qr_codes (CASE WHEN amount IS NULL THEN merchant_id END);

ALTER TABLE pm_transactions ADD (
  original_ref VARCHAR2(30 CHAR),
  refunded_ref VARCHAR2(30 CHAR),
  strong_auth  BOOLEAN DEFAULT FALSE NOT NULL,
  CONSTRAINT pm_transactions_original_uk UNIQUE (original_ref));
CREATE INDEX pm_transactions_sent_ix ON pm_transactions (sender_id, created_at);
CREATE INDEX pm_transactions_created_ix ON pm_transactions (created_at);
CREATE INDEX pm_transactions_status_ix ON pm_transactions (status, id);

-- Nạp tiền luôn miễn phí nên không cho cấu hình.
DELETE FROM pm_fee_rules WHERE type = 'TOP_UP';

CREATE SEQUENCE bo_staff_seq START WITH 1 INCREMENT BY 1;
CREATE SEQUENCE bo_adjustments_seq START WITH 1 INCREMENT BY 1;
CREATE SEQUENCE bo_disputes_seq START WITH 1 INCREMENT BY 1;
CREATE SEQUENCE bo_audit_logs_seq START WITH 1 INCREMENT BY 1;

CREATE TABLE bo_staff (
  id            NUMBER(19)                  NOT NULL,
  username      VARCHAR2(30 CHAR)           NOT NULL,
  full_name     VARCHAR2(100 CHAR)          NOT NULL,
  password_hash VARCHAR2(100 CHAR)          NOT NULL,
  role          VARCHAR2(12 CHAR)           NOT NULL,
  status        VARCHAR2(10 CHAR)           DEFAULT 'ACTIVE' NOT NULL,
  created_at    TIMESTAMP(6) WITH TIME ZONE NOT NULL,
  CONSTRAINT bo_staff_pk PRIMARY KEY (id),
  CONSTRAINT bo_staff_username_uk UNIQUE (username),
  CONSTRAINT bo_staff_role_ck CHECK (role IN ('SUPPORT','ACCOUNTANT','ADMIN')),
  CONSTRAINT bo_staff_status_ck CHECK (status IN ('ACTIVE','LOCKED'))
);

-- Hai người: người tạo không tự duyệt được, kể cả khi code sai.
CREATE TABLE bo_adjustments (
  id           NUMBER(19)                  NOT NULL,
  user_id      NUMBER(19)                  NOT NULL,
  direction    VARCHAR2(6 CHAR)            NOT NULL,
  amount       NUMBER(19)                  NOT NULL,
  counterpart  VARCHAR2(20 CHAR)           NOT NULL,
  reason       VARCHAR2(200 CHAR)          NOT NULL,
  mismatch_id  NUMBER(19),
  status       VARCHAR2(10 CHAR)           DEFAULT 'PENDING' NOT NULL,
  created_by   NUMBER(19)                  NOT NULL,
  created_at   TIMESTAMP(6) WITH TIME ZONE NOT NULL,
  decided_by   NUMBER(19),
  decided_at   TIMESTAMP(6) WITH TIME ZONE,
  transaction_ref VARCHAR2(30 CHAR),
  CONSTRAINT bo_adjustments_pk PRIMARY KEY (id),
  CONSTRAINT bo_adjustments_creator_fk FOREIGN KEY (created_by) REFERENCES bo_staff (id),
  CONSTRAINT bo_adjustments_decider_fk FOREIGN KEY (decided_by) REFERENCES bo_staff (id),
  CONSTRAINT bo_adjustments_two_people_ck CHECK (decided_by IS NULL OR decided_by <> created_by),
  CONSTRAINT bo_adjustments_amount_ck CHECK (amount > 0),
  CONSTRAINT bo_adjustments_direction_ck CHECK (direction IN ('CREDIT','DEBIT')),
  CONSTRAINT bo_adjustments_status_ck CHECK (
    (status = 'PENDING' AND decided_by IS NULL) OR (status IN ('APPROVED','REJECTED') AND decided_by IS NOT NULL))
);

CREATE TABLE bo_disputes (
  id              NUMBER(19)                  NOT NULL,
  user_id         NUMBER(19)                  NOT NULL,
  transaction_ref VARCHAR2(30 CHAR)           NOT NULL,
  message         VARCHAR2(1000 CHAR)         NOT NULL,
  status          VARCHAR2(10 CHAR)           DEFAULT 'OPEN' NOT NULL,
  answer          VARCHAR2(1000 CHAR),
  created_at      TIMESTAMP(6) WITH TIME ZONE NOT NULL,
  answered_by     NUMBER(19),
  answered_at     TIMESTAMP(6) WITH TIME ZONE,
  CONSTRAINT bo_disputes_pk PRIMARY KEY (id),
  CONSTRAINT bo_disputes_staff_fk FOREIGN KEY (answered_by) REFERENCES bo_staff (id),
  CONSTRAINT bo_disputes_status_ck CHECK (status IN ('OPEN','ANSWERED'))
);
CREATE UNIQUE INDEX bo_disputes_open_uk
  ON bo_disputes (CASE WHEN status = 'OPEN' THEN user_id END, CASE WHEN status = 'OPEN' THEN transaction_ref END);

CREATE TABLE bo_audit_logs (
  id         NUMBER(19)                  NOT NULL,
  staff_id   NUMBER(19)                  NOT NULL,
  action     VARCHAR2(40 CHAR)           NOT NULL,
  target     VARCHAR2(60 CHAR)           NOT NULL,
  detail     VARCHAR2(1000 CHAR),
  created_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
  CONSTRAINT bo_audit_logs_pk PRIMARY KEY (id),
  CONSTRAINT bo_audit_logs_staff_fk FOREIGN KEY (staff_id) REFERENCES bo_staff (id)
);

GRANT SELECT, INSERT, UPDATE ON id_step_ups TO ${app_user};
GRANT SELECT, INSERT ON id_devices TO ${app_user};
GRANT SELECT, INSERT ON pm_merchants TO ${app_user};
GRANT SELECT, INSERT, UPDATE ON pm_qr_codes TO ${app_user};
GRANT SELECT ON bo_staff_seq TO ${app_user};
GRANT SELECT ON bo_adjustments_seq TO ${app_user};
GRANT SELECT ON bo_disputes_seq TO ${app_user};
GRANT SELECT ON bo_audit_logs_seq TO ${app_user};
GRANT SELECT, INSERT, UPDATE ON bo_staff TO ${app_user};
GRANT SELECT, INSERT, UPDATE ON bo_adjustments TO ${app_user};
GRANT SELECT, INSERT, UPDATE ON bo_disputes TO ${app_user};
-- Nhật ký thao tác chỉ được thêm.
GRANT SELECT, INSERT ON bo_audit_logs TO ${app_user};
