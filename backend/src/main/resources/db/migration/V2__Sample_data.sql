-- Sample customers
INSERT INTO customers (id, name, email, phone) VALUES
    ('CUST001', '株式会社XYZカンパニー', 'info@xyzcompany.com', '03-1234-5678'),
    ('CUST002', '株式会社テスト商事', 'contact@test-corp.jp', '03-9876-5432'),
    ('CUST003', 'アクメ株式会社', 'hello@acme.co.jp', '06-1111-2222');

-- Sample customer aliases (for LLM matching)
INSERT INTO customer_aliases (customer_id, alias) VALUES
    ('CUST001', 'XYZカンパニー'),
    ('CUST001', 'XYZ Company'),
    ('CUST001', 'XYZ COMPANY'),
    ('CUST001', 'カ)XYZカンパニー'),
    ('CUST002', 'テスト商事'),
    ('CUST002', 'TEST CORP'),
    ('CUST002', 'カ)テストショウジ'),
    ('CUST003', 'アクメ'),
    ('CUST003', 'ACME'),
    ('CUST003', 'カ)アクメ');

-- Sample unpaid invoices
INSERT INTO invoices (id, invoice_number, customer_id, amount, status, issue_date, due_date, description) VALUES
    ('INV001', '2024-0001', 'CUST001', 100000.00, 'UNPAID', '2024-01-01', '2024-01-31', 'ソフトウェアライセンス料'),
    ('INV002', '2024-0002', 'CUST001', 250000.00, 'UNPAID', '2024-01-15', '2024-02-14', 'コンサルティングサービス'),
    ('INV003', '2024-0003', 'CUST002', 50000.00, 'UNPAID', '2024-01-10', '2024-02-09', '月次利用料'),
    ('INV004', '2024-0004', 'CUST003', 180000.00, 'UNPAID', '2024-01-20', '2024-02-19', '導入支援費用'),
    ('INV005', '2024-0005', 'CUST002', 75000.00, 'PAID', '2023-12-01', '2023-12-31', '既に支払済み');
