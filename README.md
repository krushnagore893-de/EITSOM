# Enterprise IT Service & Operations Management System (EITSOM)

A complete, enterprise-grade IT Service Management (ITSM) platform built with:

- **Core Java** (Java 17 bytecode — runs on JDK 17 and JDK 21)
- **Jakarta Servlet API 6.0** (Apache Tomcat 10.1.63 — JSON REST-style APIs, **NO JSP**)
- **JDBC** (`mysql-connector-j-8.3.0.jar`, `PreparedStatement`, atomic transactions)
- **MySQL 8.0+** (`eitsom_db`)
- **React.js** (HTML, CSS, JavaScript — production bundle built inside `src/main/webapp/`)
- **No JSP, No Spring Boot, No Hibernate, No Maven / `pom.xml`**

---

## Modules (14 Complete Modules)

1. **Dashboard** — Live MySQL KPIs, SLA compliance ring, MTTR, charts, and recent tickets (role-scoped).
2. **My Tickets / Ticket Management** — Create, search, filter (status/priority/category/technician/unassigned), assign technicians, update priority/status, SLA tracking, public replies & internal notes.
3. **My Assets / Asset Management (CMDB)** — Supports `LAPTOP`, `DESKTOP`, `MONITOR`, `KEYBOARD`, `MOUSE`, `PRINTER`, `SERVER`, `NETWORK`, `MOBILE`, `LICENSE`, `PERIPHERAL`; transactional **Assign**, **Unassign**, and full **Assignment History**.
4. **Knowledge Base** — Search, categories, views counter, helpful votes, staff authoring, admin delete.
5. **Employee Management** — Dedicated `employees` directory with employee codes, designations, locations, hire dates, employment statuses, department transfers, duplicate protection, and CRUD.
6. **Department Management** — Standalone view with department leads, headcount, assigned assets, ticket totals, and CRUD.
7. **Technician Management** — Support roster (`technicians` table) with specializations, L1/L2/L3 tiers, availability status, capacity limits, and live workload bars + queue jump.
8. **Reports & Analytics** — Total/pending/resolved tickets, Department-wise reports, Asset inventory & warranty expiry reports, Technician performance reports, and CSV exports.
9. **Notifications** — Automatic database-backed alerts on **Ticket Created**, **Ticket Assigned**, **Ticket Status Updated**, **Ticket Resolved**, and **Asset Assigned**, with live topbar unread badge.
10. **User Profile** — View profile, edit name/phone/title/location, and securely change password (verifies current PBKDF2 hash).
11. **Authentication & RBAC** — Secure login, self-registration, logout, **Switch Account**, `HttpOnly` sessions, and strictly **3 roles: `ADMIN`, `TECHNICIAN`, `EMPLOYEE`**.
12. **Admin Panel** — Unified control center linking all administrative modules.
13. **Change Management (CAB)** — RFC submission, risk/impact review, rollback plans, and CAB approval workflow.
14. **Security Audit Logs** — Immutable compliance trail for auth, ticket, asset, employee, technician, and change events.

---

## Database Setup / Upgrade Instructions

### Existing v1 Database (`eitsom_db`) — Non-Destructive Upgrade
1. **Back up your live database first** in MySQL Workbench (**Server → Data Export → `eitsom_db`**) or via CLI:
   ```powershell
   mysqldump -u root -p eitsom_db > eitsom_db_backup_v1.sql
   ```
   *(Your original SQL scripts were also backed up to `database/backup_v1/`.)*
2. Open MySQL Workbench, open **`database/upgrade_v2.sql`**, and execute the entire script.
   - Migrates existing `AGENT` roles → **`TECHNICIAN`** (keeps all users, passwords, and data intact).
   - Expands `assets.asset_type` to include **`MONITOR`**, **`KEYBOARD`**, **`MOUSE`**, and **`PRINTER`**.
   - Adds `departments.manager_user_id`.
   - Creates **`employees`**, **`technicians`**, **`asset_assignments`**, and **`notifications`**.
   - Backfills records from your existing data and seeds sample peripheral/printer assets + notifications.

### Fresh Database Install
Run in MySQL Workbench or CLI:
```sql
SOURCE database/schema.sql;
SOURCE database/seed.sql;
```

### Database Credentials Configuration
Configured in a single file: **`src/main/java/db.properties`** (or via environment variables `EITSOM_DB_URL`, `EITSOM_DB_USER`, `EITSOM_DB_PASSWORD`, which take precedence).

---

## Build & Deploy (Apache Tomcat 10.1.63)

```powershell
# Compile Java (--release 17), build React into src/main/webapp/, and package WAR
.\build.ps1

# Or also copy the WAR straight into Tomcat 10.1.63 webapps/
.\build.ps1 -DeployToTomcat
```

In **Eclipse**: Refresh project (`F5`) → clean/rebuild → **Run As → Run on Server (Tomcat v10.1)**.

Open: `http://localhost:8080/Enterprise_IT_Service_Management_System/`

---

## Seeded Demo Accounts (Strictly 3 Roles)

| Role | Email | Password |
| :--- | :--- | :--- |
| **ADMIN** | `admin@eitsom.com` | `Admin@123` |
| **TECHNICIAN** | `agent@eitsom.com` | `Agent@123` |
| **TECHNICIAN** | `priya.sharma@eitsom.com` | `Agent@123` |
| **EMPLOYEE** | `user@eitsom.com` | `User@123` |
| **EMPLOYEE** | `rohit.verma@eitsom.com` | `User@123` |

---

## REST-Style JSON Servlet Endpoints

| Endpoint | Methods | Access | Purpose |
| :--- | :--- | :--- | :--- |
| `/api/health` | `GET` | Public | Server & MySQL connectivity check |
| `/api/auth/login`, `/register`, `/logout`, `/me` | `POST`, `GET` | Public / Auth | Session auth & self-registration |
| `/api/dashboard` | `GET` | Authenticated | Role-scoped live KPIs & charts |
| `/api/tickets[/{id}]`, `/api/tickets/{id}/comments` | `GET/POST/PUT/DELETE` | Role-scoped | Tickets, SLA, triage, comments & notifications |
| `/api/assets[/{id}]`, `/assign`, `/unassign`, `/assignments` | `GET/POST/PUT/DELETE` | Role-scoped | CMDB assets, assign/unassign & history |
| `/api/employees[/{id}]` | `GET/POST/PUT/DELETE` | Staff / Admin | Employee directory & dept assignment |
| `/api/technicians[/{id}]` | `GET/POST/PUT/DELETE` | Staff / Admin | Technician roster & workload |
| `/api/departments[/{id}]` | `GET/POST/PUT/DELETE` | Auth / Admin | Departments & counts |
| `/api/reports` | `GET` | Staff | Analytics (dept, asset, tech performance) |
| `/api/notifications`, `/read-all`, `/{id}/read` | `GET/POST` | Authenticated | Personal alerts & unread counts |
| `/api/profile`, `/api/profile/password` | `GET/PUT/POST` | Authenticated | Edit profile & change password |
| `/api/changes[/{id}]`, `/decision` | `GET/POST/PUT/DELETE` | Staff / Admin | Change Management (CAB) |
| `/api/kb[/{id}]`, `/helpful` | `GET/POST/PUT/DELETE` | Auth / Staff | Knowledge Base |
| `/api/users[/{id}]`, `/agents` | `GET/POST/PUT/DELETE` | Staff / Admin | User RBAC & assignable tech list |
| `/api/audit-logs` | `GET` | Admin | Compliance audit trail |
