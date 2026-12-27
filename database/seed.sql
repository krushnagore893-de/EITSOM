-- ============================================================================
-- Enterprise IT Service Management System (EITSOM)
-- Realistic Enterprise Seed Data for MySQL 8.0+
-- Demo Credentials:
--   ADMIN      : admin@eitsom.com        / Admin@123
--   TECHNICIAN : agent@eitsom.com        / Agent@123
--   TECHNICIAN : priya.sharma@eitsom.com / Agent@123
--   EMPLOYEE   : user@eitsom.com         / User@123
--   EMPLOYEE   : rohit.verma@eitsom.com  / User@123
-- ============================================================================

USE eitsom_db;

-- Departments
INSERT INTO departments (name, code, description) VALUES
('IT Infrastructure & Ops', 'IT-OPS', 'Core servers, cloud platforms, networking, and enterprise help desk'),
('Information Security', 'INFOSEC', 'Cybersecurity monitoring, IAM, vulnerability response, and compliance'),
('Software Engineering', 'ENG', 'Internal product development, CI/CD pipelines, and platform engineering'),
('Finance & Accounting', 'FIN', 'Corporate finance, ERP systems, payroll, and procurement'),
('Human Resources', 'HR', 'Employee onboarding, HRIS, talent acquisition, and workplace ops'),
('Sales & Operations', 'SALES', 'CRM administration, revenue operations, and client success')
ON DUPLICATE KEY UPDATE description = VALUES(description);

-- SLA Policies
INSERT INTO sla_policies (priority, response_hours, resolution_hours, description) VALUES
('CRITICAL', 1, 4, 'Business-critical outage impacting multiple teams or production revenue'),
('HIGH', 2, 12, 'Major degradation with no immediate workaround for core workflows'),
('MEDIUM', 4, 24, 'Standard incident or service request affecting a single team or user'),
('LOW', 8, 72, 'Minor cosmetic issue, inquiry, or planned standard equipment request')
ON DUPLICATE KEY UPDATE response_hours = VALUES(response_hours), resolution_hours = VALUES(resolution_hours);

-- Users (Passwords hashed with salted PBKDF2WithHmacSHA256, 100,000 iterations)
INSERT INTO users (full_name, email, password_hash, role, department_id, job_title, phone, is_active) VALUES
('Aarav Mehta', 'admin@eitsom.com', '100000:AZeAM2GrPT5GhyavOAkpPQ==:fjiQeN6RhnpT8lO4L+YB29QoQkzfGGH52DooJVTfWTw=', 'ADMIN', (SELECT id FROM departments WHERE code='IT-OPS'), 'VP of IT Operations', '+91-98201-10001', 1),
('Vikram Nair', 'agent@eitsom.com', '100000:HnnBhJPUSX7yFncqgdLU1w==:GwHe98iNSWL2kpGYaoqRZZUSmA8UWAo8cww/B8b9Ne4=', 'TECHNICIAN', (SELECT id FROM departments WHERE code='IT-OPS'), 'Senior Systems Engineer', '+91-98201-10002', 1),
('Priya Sharma', 'priya.sharma@eitsom.com', '100000:HnnBhJPUSX7yFncqgdLU1w==:GwHe98iNSWL2kpGYaoqRZZUSmA8UWAo8cww/B8b9Ne4=', 'TECHNICIAN', (SELECT id FROM departments WHERE code='INFOSEC'), 'Security & IAM Analyst', '+91-98201-10003', 1),
('Ananya Kulkarni', 'user@eitsom.com', '100000:fbsRC3UQuAIqTRxSANz/ow==:BNUsLCxWJB6Vo7Bsk5N9Fax6RR0HShIJOIcYgGSB5EM=', 'EMPLOYEE', (SELECT id FROM departments WHERE code='FIN'), 'Financial Controller', '+91-98201-10004', 1),
('Rohit Verma', 'rohit.verma@eitsom.com', '100000:fbsRC3UQuAIqTRxSANz/ow==:BNUsLCxWJB6Vo7Bsk5N9Fax6RR0HShIJOIcYgGSB5EM=', 'EMPLOYEE', (SELECT id FROM departments WHERE code='ENG'), 'Staff Backend Engineer', '+91-98201-10005', 1),
('Sneha Iyer', 'sneha.iyer@eitsom.com', '100000:fbsRC3UQuAIqTRxSANz/ow==:BNUsLCxWJB6Vo7Bsk5N9Fax6RR0HShIJOIcYgGSB5EM=', 'EMPLOYEE', (SELECT id FROM departments WHERE code='HR'), 'People Operations Lead', '+91-98201-10006', 1)
ON DUPLICATE KEY UPDATE full_name = VALUES(full_name);

-- Tickets (Only insert if table is empty to keep repeated runs clean)
INSERT INTO tickets (ticket_number, title, description, type, category, priority, status, requester_id, assignee_id, department_id, due_at, resolved_at, closed_at, resolution_summary, created_at)
SELECT * FROM (
    SELECT 'INC-00101' AS ticket_number,
           'VPN gateway drops connections every 15 minutes' AS title,
           'Multiple remote finance staff are experiencing recurring WireGuard VPN disconnects after the weekend firewall firmware update. Reconnecting succeeds temporarily.' AS description,
           'INCIDENT' AS type, 'NETWORK' AS category, 'CRITICAL' AS priority, 'IN_PROGRESS' AS status,
           (SELECT id FROM users WHERE email='user@eitsom.com') AS requester_id,
           (SELECT id FROM users WHERE email='agent@eitsom.com') AS assignee_id,
           (SELECT id FROM departments WHERE code='FIN') AS department_id,
           DATE_ADD(NOW(), INTERVAL 2 HOUR) AS due_at,
           NULL AS resolved_at, NULL AS closed_at, NULL AS resolution_summary,
           DATE_SUB(NOW(), INTERVAL 2 HOUR) AS created_at
    UNION ALL
    SELECT 'INC-00102',
           'Production SSO login latency spike',
           'Users report 8-12 second delays during SAML authentication on the corporate identity provider portal starting around 09:30 IST.',
           'INCIDENT', 'SECURITY', 'HIGH', 'OPEN',
           (SELECT id FROM users WHERE email='rohit.verma@eitsom.com'),
           (SELECT id FROM users WHERE email='priya.sharma@eitsom.com'),
           (SELECT id FROM departments WHERE code='ENG'),
           DATE_ADD(NOW(), INTERVAL 8 HOUR), NULL, NULL, NULL,
           DATE_SUB(NOW(), INTERVAL 4 HOUR)
    UNION ALL
    SELECT 'SRQ-00103',
           'Provision AWS read-only IAM role for new analyst',
           'Please grant staging CloudWatch and RDS Performance Insights read-only access for our new quarterly audit analyst joining Finance BI.',
           'SERVICE_REQUEST', 'ACCESS', 'MEDIUM', 'PENDING',
           (SELECT id FROM users WHERE email='user@eitsom.com'),
           (SELECT id FROM users WHERE email='priya.sharma@eitsom.com'),
           (SELECT id FROM departments WHERE code='FIN'),
           DATE_ADD(NOW(), INTERVAL 18 HOUR), NULL, NULL, NULL,
           DATE_SUB(NOW(), INTERVAL 1 DAY)
    UNION ALL
    SELECT 'SRQ-00104',
           'Upgrade MacBook Pro RAM for Docker builds',
           'Requesting a hardware upgrade or replacement laptop with 32GB RAM for running local Kubernetes and microservice integration suites.',
           'SERVICE_REQUEST', 'HARDWARE', 'LOW', 'OPEN',
           (SELECT id FROM users WHERE email='rohit.verma@eitsom.com'),
           NULL,
           (SELECT id FROM departments WHERE code='ENG'),
           DATE_ADD(NOW(), INTERVAL 60 HOUR), NULL, NULL, NULL,
           DATE_SUB(NOW(), INTERVAL 12 HOUR)
    UNION ALL
    SELECT 'INC-00105',
           'Outlook shared mailbox sync stalled for HR team',
           'The careers@eitsom.com shared mailbox stopped syncing new applicant messages on desktop Outlook clients since yesterday afternoon.',
           'INCIDENT', 'EMAIL', 'HIGH', 'RESOLVED',
           (SELECT id FROM users WHERE email='sneha.iyer@eitsom.com'),
           (SELECT id FROM users WHERE email='agent@eitsom.com'),
           (SELECT id FROM departments WHERE code='HR'),
           DATE_SUB(NOW(), INTERVAL 6 HOUR), DATE_SUB(NOW(), INTERVAL 8 HOUR), NULL,
           'Cleared cached OST profile and reset OAuth delegated token on Exchange Online. Confirmed live mail flow.',
           DATE_SUB(NOW(), INTERVAL 2 DAY)
    UNION ALL
    SELECT 'PRB-00106',
           'Recurring memory leak in reporting microservice',
           'Monthly PDF consolidation batch job consumes >92% heap on node prod-rep-02, triggering automatic container restarts.',
           'PROBLEM', 'CLOUD', 'HIGH', 'IN_PROGRESS',
           (SELECT id FROM users WHERE email='rohit.verma@eitsom.com'),
           (SELECT id FROM users WHERE email='agent@eitsom.com'),
           (SELECT id FROM departments WHERE code='ENG'),
           DATE_SUB(NOW(), INTERVAL 3 HOUR), NULL, NULL, NULL,
           DATE_SUB(NOW(), INTERVAL 3 DAY)
    UNION ALL
    SELECT 'INC-00107',
           'IntelliJ IDEA Enterprise license activation failure',
           'Floating license server returns HTTP 403 after switching corporate Wi-Fi subnet from Floor 3 to Floor 5.',
           'INCIDENT', 'SOFTWARE', 'MEDIUM', 'RESOLVED',
           (SELECT id FROM users WHERE email='rohit.verma@eitsom.com'),
           (SELECT id FROM users WHERE email='agent@eitsom.com'),
           (SELECT id FROM departments WHERE code='ENG'),
           DATE_SUB(NOW(), INTERVAL 1 DAY), DATE_SUB(NOW(), INTERVAL 1 DAY), DATE_SUB(NOW(), INTERVAL 20 HOUR),
           'Whitelisted Floor 5 VLAN CIDR in the JetBrains license server ACL.',
           DATE_SUB(NOW(), INTERVAL 4 DAY)
    UNION ALL
    SELECT 'SRQ-00108',
           'New hire onboarding bundle - January cohort',
           'Provision laptop, corporate email, Slack, Jira, and badge access for 3 incoming associates starting January 4.',
           'SERVICE_REQUEST', 'ACCESS', 'MEDIUM', 'CLOSED',
           (SELECT id FROM users WHERE email='sneha.iyer@eitsom.com'),
           (SELECT id FROM users WHERE email='priya.sharma@eitsom.com'),
           (SELECT id FROM departments WHERE code='HR'),
           DATE_SUB(NOW(), INTERVAL 2 DAY), DATE_SUB(NOW(), INTERVAL 3 DAY), DATE_SUB(NOW(), INTERVAL 2 DAY),
           'All hardware imaged, MFA enrolled, and welcome packets handed to HR.',
           DATE_SUB(NOW(), INTERVAL 5 DAY)
) AS seed_tickets
WHERE NOT EXISTS (SELECT 1 FROM tickets WHERE ticket_number = seed_tickets.ticket_number);

-- Ticket Comments
INSERT INTO ticket_comments (ticket_id, author_id, body, is_internal, created_at)
SELECT (SELECT id FROM tickets WHERE ticket_number='INC-00101'),
       (SELECT id FROM users WHERE email='agent@eitsom.com'),
       'Investigating keepalive timeout values on the primary Palo Alto / WireGuard gateway. Seeing DPD retries peaking every 900 seconds.',
       1, DATE_SUB(NOW(), INTERVAL 90 MINUTE)
WHERE EXISTS (SELECT 1 FROM tickets WHERE ticket_number='INC-00101')
  AND NOT EXISTS (SELECT 1 FROM ticket_comments WHERE ticket_id=(SELECT id FROM tickets WHERE ticket_number='INC-00101'));

INSERT INTO ticket_comments (ticket_id, author_id, body, is_internal, created_at)
SELECT (SELECT id FROM tickets WHERE ticket_number='INC-00101'),
       (SELECT id FROM users WHERE email='agent@eitsom.com'),
       'Hi Ananya, we identified the root cause after the weekend patch and are scheduling a hotfix window. Temporary workaround: switch to the Secondary EU/IN VPN profile.',
       0, DATE_SUB(NOW(), INTERVAL 45 MINUTE)
WHERE EXISTS (SELECT 1 FROM tickets WHERE ticket_number='INC-00101')
  AND (SELECT COUNT(*) FROM ticket_comments WHERE ticket_id=(SELECT id FROM tickets WHERE ticket_number='INC-00101')) = 1;

-- Assets (CMDB)
INSERT INTO assets (asset_tag, name, asset_type, manufacturer, model, serial_number, status, assigned_to, department_id, location, purchase_date, warranty_expiry, cost, notes) VALUES
('AST-LPT-001', 'Executive MacBook Pro 16"', 'LAPTOP', 'Apple', 'MacBook Pro M3 Max 36GB', 'C02ZM1X9MD6R', 'ASSIGNED', (SELECT id FROM users WHERE email='admin@eitsom.com'), (SELECT id FROM departments WHERE code='IT-OPS'), 'HQ - Floor 6', '2025-02-14', '2028-02-14', 3499.00, 'Primary admin workstation'),
('AST-LPT-002', 'Dell Latitude 7440', 'LAPTOP', 'Dell', 'Latitude 7440 i7 16GB', 'DL7440-88912', 'ASSIGNED', (SELECT id FROM users WHERE email='user@eitsom.com'), (SELECT id FROM departments WHERE code='FIN'), 'HQ - Floor 4', '2025-06-10', '2028-06-10', 1650.00, 'BitLocker enabled'),
('AST-LPT-003', 'Lenovo ThinkPad X1 Carbon', 'LAPTOP', 'Lenovo', 'X1 Carbon Gen 11', 'LN-X1-55109', 'ASSIGNED', (SELECT id FROM users WHERE email='rohit.verma@eitsom.com'), (SELECT id FROM departments WHERE code='ENG'), 'HQ - Floor 5', '2025-04-02', '2028-04-02', 2199.00, 'Linux dual-boot approved'),
('AST-SRV-001', 'Primary Application Server', 'SERVER', 'Dell', 'PowerEdge R750xs', 'PE750-DC01-A', 'ASSIGNED', NULL, (SELECT id FROM departments WHERE code='IT-OPS'), 'DC-Mumbai Rack B2', '2024-09-01', '2029-09-01', 12800.00, 'Hosts Tomcat EITSOM production cluster'),
('AST-NET-001', 'Core Firewall Appliance', 'NETWORK', 'Palo Alto', 'PA-1410', 'PA1410-FW902', 'MAINTENANCE', NULL, (SELECT id FROM departments WHERE code='INFOSEC'), 'DC-Mumbai Rack A1', '2024-03-15', '2027-03-15', 8400.00, 'Hotfix pending for VPN DPD issue'),
('AST-LIC-001', 'JetBrains All Products Pack (25 seats)', 'LICENSE', 'JetBrains', 'Enterprise Annual', 'JB-ENT-2026-01', 'ASSIGNED', NULL, (SELECT id FROM departments WHERE code='ENG'), 'Cloud License Server', '2026-01-01', '2027-01-01', 14250.00, 'Auto-renewal enabled'),
('AST-LPT-004', 'HP EliteBook 840 G10', 'LAPTOP', 'HP', 'EliteBook 840 G10', 'HP840-77412', 'IN_STOCK', NULL, (SELECT id FROM departments WHERE code='IT-OPS'), 'IT Storage Room 3B', '2026-05-20', '2029-05-20', 1480.00, 'Imaged and ready for new hire'),
('AST-MOB-001', 'iPhone 15 Pro Corporate Test Device', 'MOBILE', 'Apple', 'iPhone 15 Pro 256GB', 'IP15P-QA-009', 'RETIRED', NULL, (SELECT id FROM departments WHERE code='ENG'), 'IT Archive Vault', '2023-10-12', '2025-10-12', 1199.00, 'Replaced by iPhone 17 test pool')
ON DUPLICATE KEY UPDATE name = VALUES(name);

-- Change Requests (CAB)
INSERT INTO change_requests (change_number, title, description, change_type, risk_level, impact, status, requested_by, approved_by, scheduled_start, scheduled_end, rollback_plan, approval_notes, decided_at)
SELECT * FROM (
    SELECT 'CHG-00001' AS change_number,
           'Upgrade MySQL 8.0.35 to 8.0.40 on Reporting Replica' AS title,
           'Apply latest security patches and InnoDB performance fixes on the read replica before promoting to primary in Q1.' AS description,
           'NORMAL' AS change_type, 'MEDIUM' AS risk_level, 'LOW' AS impact, 'PENDING_APPROVAL' AS status,
           (SELECT id FROM users WHERE email='agent@eitsom.com') AS requested_by,
           NULL AS approved_by,
           DATE_ADD(NOW(), INTERVAL 2 DAY) AS scheduled_start,
           DATE_ADD(DATE_ADD(NOW(), INTERVAL 2 DAY), INTERVAL 2 HOUR) AS scheduled_end,
           'Revert EBS snapshot taken 15 minutes prior to maintenance window and re-point replica DNS.' AS rollback_plan,
           NULL AS approval_notes, NULL AS decided_at
    UNION ALL
    SELECT 'CHG-00002',
           'Emergency Hotfix: Palo Alto VPN Keepalive Timer',
           'Increase DPD interval from 900s to 3600s and patch PAN-OS minor build to resolve INC-00101 client disconnects.',
           'EMERGENCY', 'HIGH', 'HIGH', 'APPROVED',
           (SELECT id FROM users WHERE email='agent@eitsom.com'),
           (SELECT id FROM users WHERE email='admin@eitsom.com'),
           DATE_ADD(NOW(), INTERVAL 4 HOUR),
           DATE_ADD(NOW(), INTERVAL 5 HOUR),
           'Roll back firewall configuration commit ID #4821 from automated backup.',
           'Approved by CAB due to active critical incident INC-00101.',
           DATE_SUB(NOW(), INTERVAL 20 MINUTE)
    UNION ALL
    SELECT 'CHG-00003',
           'Rotate TLS Certificates for Internal API Gateway',
           'Replace expiring wildcard TLS certificates across load balancers and Tomcat edge proxies.',
           'STANDARD', 'LOW', 'LOW', 'IMPLEMENTED',
           (SELECT id FROM users WHERE email='priya.sharma@eitsom.com'),
           (SELECT id FROM users WHERE email='admin@eitsom.com'),
           DATE_SUB(NOW(), INTERVAL 3 DAY),
           DATE_SUB(NOW(), INTERVAL 3 DAY),
           'Re-activate archived previous PEM bundle inside secrets manager.',
           'Zero-downtime rolling reload verified.',
           DATE_SUB(NOW(), INTERVAL 4 DAY)
) AS seed_changes
WHERE NOT EXISTS (SELECT 1 FROM change_requests WHERE change_number = seed_changes.change_number);

-- Knowledge Base Articles
INSERT INTO knowledge_articles (article_code, title, category, summary, content, tags, author_id, status, views_count, helpful_count) VALUES
('KB-0001', 'How to Configure Corporate WireGuard VPN & MFA', 'NETWORK', 'Step-by-step setup guide for connecting remotely on Windows, macOS, and Linux.',
'1. Download the approved WireGuard client from the internal software center.\n2. Sign in to the Identity Portal and enroll your hardware security key or authenticator app.\n3. Import the generated profile ("Corporate-Primary-IN" or "Corporate-Secondary-EU").\n4. Click Activate and verify access to internal applications.\n\nTroubleshooting:\n- If disconnects occur every 15 minutes, switch to the Secondary profile while IT Ops applies hotfix CHG-00002.\n- Ensure local router does not block UDP port 51820.',
'vpn, wireguard, remote, mfa, network', (SELECT id FROM users WHERE email='agent@eitsom.com'), 'PUBLISHED', 342, 48),
('KB-0002', 'Resetting Your Corporate Password & Unlocking Locked Accounts', 'ACCESS', 'Self-service recovery procedure after 5 failed sign-in attempts.',
'If your account is locked after multiple failed attempts:\n1. Wait 15 minutes for automatic cool-down, or open the Password Self-Service portal.\n2. Verify identity via SMS/Authenticator OTP.\n3. Choose a strong passphrase of at least 12 characters with mixed case, numbers, and symbols.\n4. Re-authenticate Outlook, Slack, and VPN clients.\n\nNote: IT Help Desk agents will never ask for your password.',
'password, unlock, sso, iam, security', (SELECT id FROM users WHERE email='priya.sharma@eitsom.com'), 'PUBLISHED', 518, 86),
('KB-0003', 'Requesting Enterprise Software Licenses & Developer Tools', 'SOFTWARE', 'Approval workflow and typical turnaround time for paid tools.',
'Standard developer software (VS Code, Git, Docker Desktop, Postman) can be installed directly.\nCommercial licenses (JetBrains, Figma, Adobe Creative Cloud, Power BI Pro) require:\n1. Create a Service Request ticket under category SOFTWARE.\n2. Include your manager email and business justification.\n3. Expected fulfillment SLA is 24 business hours after manager sign-off.',
'software, license, jetbrains, approval', (SELECT id FROM users WHERE email='admin@eitsom.com'), 'PUBLISHED', 194, 29),
('KB-0004', 'Zero-Trust Phishing Reporting & Incident Escalation Policy', 'SECURITY', 'What to do immediately when you receive a suspicious email or attachment.',
'Do NOT click links, enter credentials, or forward suspicious messages to colleagues.\n1. Use the "Report Phish" button in Outlook or forward as an attachment to soc@eitsom.com.\n2. If you clicked a link, immediately disconnect Wi-Fi/Ethernet and call the IT Security Hotline.\n3. Raise a CRITICAL Security Incident ticket in EITSOM so SOC can rotate your active sessions.',
'phishing, security, incident, policy, soc', (SELECT id FROM users WHERE email='priya.sharma@eitsom.com'), 'PUBLISHED', 276, 63),
('KB-0005', 'Laptop Hardware Refresh & Warranty Replacement Guide', 'HARDWARE', 'Eligibility schedule and return checklist for corporate laptops.',
'Corporate laptops are eligible for refresh every 36 months.\nFor urgent hardware failures (battery swelling, cracked screen, motherboard fault):\n- Open an Incident under category HARDWARE with your Asset Tag (printed on the underside, e.g., AST-LPT-002).\n- Back up local documents to OneDrive/Google Drive prior to swap.\n- Loaner machines are available from IT Storage Room 3B.',
'laptop, hardware, warranty, asset, replacement', (SELECT id FROM users WHERE email='agent@eitsom.com'), 'PUBLISHED', 129, 17)
ON DUPLICATE KEY UPDATE title = VALUES(title);

-- Initial Audit Logs
INSERT INTO audit_logs (user_id, user_email, action, entity_type, entity_id, details, ip_address, created_at)
SELECT * FROM (
    SELECT (SELECT id FROM users WHERE email='admin@eitsom.com') AS user_id, 'admin@eitsom.com' AS user_email, 'CHANGE_APPROVED' AS action, 'CHANGE' AS entity_type, 'CHG-00002' AS entity_id, 'CAB approved emergency VPN keepalive hotfix' AS details, '10.24.1.14' AS ip_address, DATE_SUB(NOW(), INTERVAL 20 MINUTE) AS created_at
    UNION ALL
    SELECT (SELECT id FROM users WHERE email='agent@eitsom.com'), 'agent@eitsom.com', 'TICKET_UPDATED', 'TICKET', 'INC-00105', 'Resolved shared mailbox sync outage for HR', '10.24.1.22', DATE_SUB(NOW(), INTERVAL 8 HOUR)
    UNION ALL
    SELECT (SELECT id FROM users WHERE email='priya.sharma@eitsom.com'), 'priya.sharma@eitsom.com', 'KB_CREATED', 'KNOWLEDGE', 'KB-0004', 'Published Zero-Trust Phishing Reporting Policy', '10.24.2.9', DATE_SUB(NOW(), INTERVAL 1 DAY)
    UNION ALL
    SELECT (SELECT id FROM users WHERE email='admin@eitsom.com'), 'admin@eitsom.com', 'ASSET_UPDATED', 'ASSET', 'AST-NET-001', 'Marked firewall appliance status as MAINTENANCE', '10.24.1.14', DATE_SUB(NOW(), INTERVAL 2 DAY)
) AS seed_logs
WHERE NOT EXISTS (SELECT 1 FROM audit_logs LIMIT 1);

-- ============================================================================
-- v2 Seed Additions: Employees, Technicians, New Asset Types, Assignments, Notifications
-- ============================================================================

INSERT INTO employees (user_id, employee_code, department_id, designation, phone, office_location, hire_date, employment_status)
SELECT
    u.id,
    CONCAT('EMP-', LPAD(u.id, 4, '0')),
    u.department_id,
    u.job_title,
    u.phone,
    'HQ - Main Campus',
    CURDATE(),
    IF(u.is_active = 1, 'ACTIVE', 'TERMINATED')
FROM users u
WHERE NOT EXISTS (SELECT 1 FROM employees e WHERE e.user_id = u.id);

INSERT INTO technicians (user_id, employee_code, specialization, skill_level, availability, max_active_tickets)
SELECT
    u.id,
    CONCAT('TECH-', LPAD(u.id, 4, '0')),
    CASE WHEN u.email = 'priya.sharma@eitsom.com' THEN 'SECURITY' ELSE 'HARDWARE' END,
    'L2',
    'AVAILABLE',
    15
FROM users u
WHERE u.role = 'TECHNICIAN'
  AND NOT EXISTS (SELECT 1 FROM technicians t WHERE t.user_id = u.id);

UPDATE departments
SET manager_user_id = (SELECT id FROM users WHERE email = 'admin@eitsom.com' LIMIT 1)
WHERE code = 'IT-OPS' AND manager_user_id IS NULL;

INSERT INTO assets (asset_tag, name, asset_type, manufacturer, model, serial_number, status, assigned_to, department_id, location, purchase_date, warranty_expiry, cost, notes)
VALUES
('AST-MON-001', 'Dell UltraSharp 27" 4K Monitor', 'MONITOR', 'Dell', 'U2723QE', 'DL-U27-44012', 'ASSIGNED',
    (SELECT id FROM users WHERE email = 'user@eitsom.com' LIMIT 1),
    (SELECT id FROM departments WHERE code = 'FIN' LIMIT 1),
    'HQ - Floor 4', '2025-07-12', '2028-07-12', 580.00, 'USB-C hub monitor'),
('AST-KBD-001', 'Logitech MX Keys Wireless Keyboard', 'KEYBOARD', 'Logitech', 'MX Keys S', 'LG-MXK-99301', 'ASSIGNED',
    (SELECT id FROM users WHERE email = 'rohit.verma@eitsom.com' LIMIT 1),
    (SELECT id FROM departments WHERE code = 'ENG' LIMIT 1),
    'HQ - Floor 5', '2025-09-01', '2027-09-01', 110.00, 'Ergonomic wireless keyboard'),
('AST-MOU-001', 'Logitech MX Master 3S Mouse', 'MOUSE', 'Logitech', 'MX Master 3S', 'LG-MXM-88410', 'IN_STOCK',
    NULL,
    (SELECT id FROM departments WHERE code = 'IT-OPS' LIMIT 1),
    'IT Storage Room 3B', '2026-01-15', '2028-01-15', 99.00, 'Ready for deployment'),
('AST-PRT-001', 'HP LaserJet Enterprise M507dn', 'PRINTER', 'HP', 'LaserJet M507dn', 'HP-LJ507-22019', 'ASSIGNED',
    NULL,
    (SELECT id FROM departments WHERE code = 'FIN' LIMIT 1),
    'HQ - Floor 4 Print Bay', '2024-11-05', '2027-11-05', 890.00, 'Shared department network printer')
ON DUPLICATE KEY UPDATE name = VALUES(name);

INSERT INTO asset_assignments (asset_id, employee_id, assigned_by, status, condition_on_assign, notes)
SELECT a.id, e.id, (SELECT id FROM users WHERE role = 'ADMIN' ORDER BY id ASC LIMIT 1), 'ACTIVE', 'Good', 'Initial assignment'
FROM assets a
JOIN employees e ON e.user_id = a.assigned_to
WHERE a.assigned_to IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM asset_assignments aa WHERE aa.asset_id = a.id AND aa.status = 'ACTIVE');

INSERT INTO notifications (user_id, ticket_id, type, title, message, is_read)
SELECT
    t.requester_id,
    t.id,
    CASE
        WHEN t.status IN ('RESOLVED', 'CLOSED') THEN 'TICKET_RESOLVED'
        WHEN t.assignee_id IS NOT NULL THEN 'TICKET_ASSIGNED'
        ELSE 'TICKET_CREATED'
    END,
    CONCAT(t.ticket_number, ': ', LEFT(t.title, 80)),
    CASE
        WHEN t.status IN ('RESOLVED', 'CLOSED') THEN CONCAT('Your ticket ', t.ticket_number, ' has been marked ', t.status, '.')
        WHEN t.assignee_id IS NOT NULL THEN CONCAT('Your ticket ', t.ticket_number, ' has been assigned to a technician.')
        ELSE CONCAT('Your ticket ', t.ticket_number, ' has been created and queued for triage.')
    END,
    0
FROM tickets t
WHERE NOT EXISTS (SELECT 1 FROM notifications LIMIT 1)
LIMIT 5;
