CREATE TABLE lg_accounts (
  id            NUMBER(19) GENERATED ALWAYS AS IDENTITY,
  code          VARCHAR2(50 CHAR)           NOT NULL,
  account_type  VARCHAR2(20 CHAR)           NOT NULL,
  normal_side   CHAR(1 CHAR)                NOT NULL,
  owner_user_id NUMBER(19),
  -- Chỉ ví lưu số dư. Tài khoản hệ thống tính từ LG_ENTRIES để mọi giao dịch không phải xếp hàng chờ một dòng.
  balance       NUMBER(19),
  status        VARCHAR2(10 CHAR)           DEFAULT 'ACTIVE' NOT NULL,
  created_at    TIMESTAMP(6) WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
  CONSTRAINT lg_accounts_pk PRIMARY KEY (id),
  CONSTRAINT lg_accounts_code_uk UNIQUE (code),
  CONSTRAINT lg_accounts_owner_uk UNIQUE (owner_user_id),
  CONSTRAINT lg_accounts_side_ck CHECK (normal_side IN ('D','C')),
  CONSTRAINT lg_accounts_status_ck CHECK (status IN ('ACTIVE','LOCKED')),
  CONSTRAINT lg_accounts_wallet_ck CHECK (
    (account_type = 'USER_WALLET' AND owner_user_id IS NOT NULL AND balance IS NOT NULL AND balance >= 0)
    OR (account_type <> 'USER_WALLET' AND owner_user_id IS NULL AND balance IS NULL))
);

CREATE TABLE lg_journals (
  id        NUMBER(19) GENERATED ALWAYS AS IDENTITY,
  reference VARCHAR2(60 CHAR)           NOT NULL,
  kind      VARCHAR2(30 CHAR)           NOT NULL,
  posted_at TIMESTAMP(6) WITH TIME ZONE DEFAULT SYSTIMESTAMP NOT NULL,
  CONSTRAINT lg_journals_pk PRIMARY KEY (id),
  CONSTRAINT lg_journals_reference_uk UNIQUE (reference)
);

CREATE TABLE lg_entries (
  id            NUMBER(19) GENERATED ALWAYS AS IDENTITY,
  journal_id    NUMBER(19)   NOT NULL,
  account_id    NUMBER(19)   NOT NULL,
  side          CHAR(1 CHAR) NOT NULL,
  amount        NUMBER(19)   NOT NULL,
  balance_after NUMBER(19),
  CONSTRAINT lg_entries_pk PRIMARY KEY (id),
  CONSTRAINT lg_entries_journal_fk FOREIGN KEY (journal_id) REFERENCES lg_journals (id),
  CONSTRAINT lg_entries_account_fk FOREIGN KEY (account_id) REFERENCES lg_accounts (id),
  CONSTRAINT lg_entries_side_ck CHECK (side IN ('D','C')),
  CONSTRAINT lg_entries_amount_ck CHECK (amount > 0)
);
CREATE INDEX lg_entries_journal_ix ON lg_entries (journal_id);
CREATE INDEX lg_entries_account_ix ON lg_entries (account_id, id);

INSERT INTO lg_accounts (code, account_type, normal_side) VALUES ('BANK_ESCROW', 'BANK_ESCROW', 'D');
INSERT INTO lg_accounts (code, account_type, normal_side) VALUES ('PAYOUT_CLEARING', 'PAYOUT_CLEARING', 'C');
INSERT INTO lg_accounts (code, account_type, normal_side) VALUES ('FEE_REVENUE', 'FEE_REVENUE', 'C');

-- Sổ chỉ được thêm: backend không có quyền UPDATE hay DELETE trên bút toán.
GRANT SELECT, INSERT, UPDATE ON lg_accounts TO ${app_user};
GRANT SELECT, INSERT ON lg_journals TO ${app_user};
GRANT SELECT, INSERT ON lg_entries TO ${app_user};
