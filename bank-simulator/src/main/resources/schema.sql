CREATE TABLE IF NOT EXISTS accounts (
  account_no  VARCHAR(20)  PRIMARY KEY,
  bank_code   VARCHAR(10)  NOT NULL,
  holder_name VARCHAR(100) NOT NULL,
  phone       VARCHAR(15)  NOT NULL,
  balance     BIGINT       NOT NULL CHECK (balance >= 0)
);

CREATE TABLE IF NOT EXISTS links (
  id           VARCHAR(36) PRIMARY KEY,
  account_no   VARCHAR(20) NOT NULL REFERENCES accounts (account_no),
  otp          VARCHAR(6)  NOT NULL,
  attempts     INT         DEFAULT 0 NOT NULL,
  expires_at   TIMESTAMP WITH TIME ZONE NOT NULL,
  token        VARCHAR(64) UNIQUE
);

CREATE TABLE IF NOT EXISTS orders (
  reference    VARCHAR(40) PRIMARY KEY,
  kind         VARCHAR(10) NOT NULL,
  account_no   VARCHAR(20) NOT NULL REFERENCES accounts (account_no),
  amount       BIGINT      NOT NULL CHECK (amount > 0),
  status       VARCHAR(10) NOT NULL,
  reason       VARCHAR(40),
  process_at   TIMESTAMP WITH TIME ZONE NOT NULL,
  completed_at TIMESTAMP WITH TIME ZONE
);

CREATE TABLE IF NOT EXISTS webhooks (
  id        IDENTITY PRIMARY KEY,
  event_id  VARCHAR(36) NOT NULL,
  reference VARCHAR(40) NOT NULL,
  send_at   TIMESTAMP WITH TIME ZONE NOT NULL,
  attempts  INT     DEFAULT 0 NOT NULL,
  done      BOOLEAN DEFAULT FALSE NOT NULL
);

-- Lỗi cố ý cài vào sao kê. Lưu lại để tải bao nhiêu lần cũng ra cùng một file, và để kiểm tra PayHub bắt đủ chưa.
CREATE TABLE IF NOT EXISTS statement_errors (
  statement_date DATE        NOT NULL,
  reference      VARCHAR(40) NOT NULL,
  kind           VARCHAR(15) NOT NULL,
  PRIMARY KEY (statement_date, reference)
);
