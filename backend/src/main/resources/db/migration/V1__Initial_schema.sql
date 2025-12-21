-- Customers table
CREATE TABLE customers (
    id VARCHAR(255) PRIMARY KEY,
    name VARCHAR(500) NOT NULL,
    email VARCHAR(255),
    phone VARCHAR(50)
);

-- Customer aliases (for LLM matching)
CREATE TABLE customer_aliases (
    customer_id VARCHAR(255) NOT NULL,
    alias VARCHAR(500) NOT NULL,
    FOREIGN KEY (customer_id) REFERENCES customers(id) ON DELETE CASCADE
);

CREATE INDEX idx_customer_aliases_customer_id ON customer_aliases(customer_id);

-- Invoices table
CREATE TABLE invoices (
    id VARCHAR(255) PRIMARY KEY,
    invoice_number VARCHAR(100) NOT NULL UNIQUE,
    customer_id VARCHAR(255) NOT NULL,
    amount DECIMAL(19, 2) NOT NULL CHECK (amount > 0),
    status VARCHAR(50) NOT NULL CHECK (status IN ('UNPAID', 'PAID', 'CANCELLED', 'OVERDUE')),
    issue_date DATE NOT NULL,
    due_date DATE NOT NULL,
    description VARCHAR(1000),
    FOREIGN KEY (customer_id) REFERENCES customers(id)
);

CREATE INDEX idx_invoices_status ON invoices(status);
CREATE INDEX idx_invoices_customer_id ON invoices(customer_id);
CREATE INDEX idx_invoices_status_customer_id ON invoices(status, customer_id);

-- Snapshots table (immutable)
CREATE TABLE snapshots (
    id VARCHAR(255) PRIMARY KEY,  -- BLAKE3 hash
    payload TEXT NOT NULL,         -- JCS normalized JSON
    created_at TIMESTAMP NOT NULL,
    content_type VARCHAR(255) NOT NULL
);

CREATE INDEX idx_snapshots_created_at ON snapshots(created_at);
CREATE INDEX idx_snapshots_content_type ON snapshots(content_type);

-- Comments
COMMENT ON TABLE customers IS '顧客マスタ';
COMMENT ON TABLE customer_aliases IS '顧客名バリエーション（LLMマッチング用）';
COMMENT ON TABLE invoices IS '請求書';
COMMENT ON TABLE snapshots IS '不変スナップショット（Edge層の出力を正規化したもの）';
COMMENT ON COLUMN snapshots.id IS 'BLAKE3ハッシュ（コンテンツアドレス指定）';
COMMENT ON COLUMN snapshots.payload IS 'JCS正規化されたJSON';
