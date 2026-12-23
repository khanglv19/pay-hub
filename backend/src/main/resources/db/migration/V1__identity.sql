CREATE SEQUENCE id_users_seq START WITH 1 INCREMENT BY 50;
CREATE SEQUENCE id_otps_seq START WITH 1 INCREMENT BY 50;
CREATE SEQUENCE id_refresh_tokens_seq START WITH 1 INCREMENT BY 50;

CREATE TABLE id_users (
  id                 NUMBER(19)                  NOT NULL,
  phone              VARCHAR2(15 CHAR)           NOT NULL,
  email              VARCHAR2(200 CHAR)          NOT NULL,
  password_hash      VARCHAR2(100 CHAR)          NOT NULL,
  full_name          VARCHAR2(100 CHAR)          NOT NULL,
  status             VARCHAR2(20 CHAR)           NOT NULL,
  failed_logins      NUMBER(10)                  DEFAULT 0 NOT NULL,
  login_locked_until TIMESTAMP(6) WITH TIME ZONE,
  created_at         TIMESTAMP(6) WITH TIME ZONE NOT NULL,
  CONSTRAINT id_users_pk PRIMARY KEY (id),
  CONSTRAINT id_users_phone_uk UNIQUE (phone),
  CONSTRAINT id_users_email_uk UNIQUE (email),
  CONSTRAINT id_users_status_ck CHECK (status IN ('PENDING_EMAIL','PENDING_KYC','PENDING_PIN','ACTIVE','LOCKED'))
);

-- Số giấy tờ được mã hóa AES-GCM; id_number_hash (HMAC) chỉ để chặn một người mở hai ví.
CREATE TABLE id_kyc_profiles (
  user_id        NUMBER(19)                  NOT NULL,
  full_name      VARCHAR2(100 CHAR)          NOT NULL,
  date_of_birth  DATE                        NOT NULL,
  id_number_enc  VARCHAR2(200 CHAR)          NOT NULL,
  id_number_hash VARCHAR2(64 CHAR)           NOT NULL,
  verified_at    TIMESTAMP(6) WITH TIME ZONE NOT NULL,
  CONSTRAINT id_kyc_profiles_pk PRIMARY KEY (user_id),
  CONSTRAINT id_kyc_profiles_user_fk FOREIGN KEY (user_id) REFERENCES id_users (id),
  CONSTRAINT id_kyc_profiles_number_uk UNIQUE (id_number_hash)
);

CREATE TABLE id_pins (
  user_id      NUMBER(19)                  NOT NULL,
  pin_hash     VARCHAR2(100 CHAR)          NOT NULL,
  failed_count NUMBER(10)                  DEFAULT 0 NOT NULL,
  updated_at   TIMESTAMP(6) WITH TIME ZONE NOT NULL,
  CONSTRAINT id_pins_pk PRIMARY KEY (user_id),
  CONSTRAINT id_pins_user_fk FOREIGN KEY (user_id) REFERENCES id_users (id)
);

CREATE TABLE id_otps (
  id          NUMBER(19)                  NOT NULL,
  user_id     NUMBER(19)                  NOT NULL,
  purpose     VARCHAR2(20 CHAR)           NOT NULL,
  code_hash   VARCHAR2(64 CHAR)           NOT NULL,
  attempts    NUMBER(10)                  DEFAULT 0 NOT NULL,
  created_at  TIMESTAMP(6) WITH TIME ZONE NOT NULL,
  expires_at  TIMESTAMP(6) WITH TIME ZONE NOT NULL,
  consumed_at TIMESTAMP(6) WITH TIME ZONE,
  CONSTRAINT id_otps_pk PRIMARY KEY (id),
  CONSTRAINT id_otps_user_fk FOREIGN KEY (user_id) REFERENCES id_users (id)
);
CREATE INDEX id_otps_user_ix ON id_otps (user_id, purpose, id);

CREATE TABLE id_refresh_tokens (
  id         NUMBER(19)                  NOT NULL,
  user_id    NUMBER(19)                  NOT NULL,
  family_id  VARCHAR2(36 CHAR)           NOT NULL,
  token_hash VARCHAR2(64 CHAR)           NOT NULL,
  expires_at TIMESTAMP(6) WITH TIME ZONE NOT NULL,
  rotated_at TIMESTAMP(6) WITH TIME ZONE,
  revoked_at TIMESTAMP(6) WITH TIME ZONE,
  CONSTRAINT id_refresh_tokens_pk PRIMARY KEY (id),
  CONSTRAINT id_refresh_tokens_user_fk FOREIGN KEY (user_id) REFERENCES id_users (id),
  CONSTRAINT id_refresh_tokens_hash_uk UNIQUE (token_hash)
);
CREATE INDEX id_refresh_tokens_family_ix ON id_refresh_tokens (family_id);
CREATE INDEX id_refresh_tokens_user_ix ON id_refresh_tokens (user_id);

GRANT SELECT ON id_users_seq TO ${app_user};
GRANT SELECT ON id_otps_seq TO ${app_user};
GRANT SELECT ON id_refresh_tokens_seq TO ${app_user};
GRANT SELECT, INSERT, UPDATE ON id_users TO ${app_user};
GRANT SELECT, INSERT, UPDATE ON id_kyc_profiles TO ${app_user};
GRANT SELECT, INSERT, UPDATE ON id_pins TO ${app_user};
GRANT SELECT, INSERT, UPDATE ON id_otps TO ${app_user};
GRANT SELECT, INSERT, UPDATE ON id_refresh_tokens TO ${app_user};
