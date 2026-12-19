# Rally — Production Deployment Guide (Azure + `joinrally.dev`)

Target production topology for Rally using **Azure for Students** and **Name.com (`joinrally.dev`)**:

- **Frontend (`https://joinrally.dev`, `https://www.joinrally.dev`):** Azure Static Web Apps (Free Tier)
- **Backend (`https://api.joinrally.dev`):** Azure App Service (`Basic B1` Linux, Java 17 SE, Always On)
- **Database:** Azure Database for PostgreSQL Flexible Server (`Burstable B1ms`, PostgreSQL 16)
- **External SaaS Integrations:** LiveKit Cloud, Cloudinary, Google OAuth 2.0, Resend, GitHub API PAT

---

## 1. Repository Files Already Prepared

- [rally-frontend/public/staticwebapp.config.json](../rally-frontend/public/staticwebapp.config.json) — SPA fallback rewrite to `/index.html` (excluding `/assets/*`, `/brand/*`, `/images/*`) and security response headers.
- [rally-backend/src/main/resources/application-prod.yml](../rally-backend/src/main/resources/application-prod.yml) — PostgreSQL SSL datasource with `B1ms`-safe Hikari defaults (`maximum-pool-size: 10`, `minimum-idle: 2`), `ddl-auto: validate`, Flyway enabled, graceful shutdown, native reverse-proxy headers (`X-Forwarded-*`), `AUTH_COOKIE_DOMAIN: joinrally.dev`, `CORS_ALLOWED_ORIGINS`, and `OAUTH2_FRONTEND_BASE_URL`.
- [.github/workflows/frontend-ci-cd.yml](../.github/workflows/frontend-ci-cd.yml) — Runs `npm test` + `npm run build` (`Node 24`) and deploys `rally-frontend/dist` to Azure Static Web Apps when `AZURE_DEPLOY_ENABLED=true` or triggered manually.
- [.github/workflows/backend-ci-cd.yml](../.github/workflows/backend-ci-cd.yml) — Runs `./mvnw -B test` + `./mvnw -B package` (`Java 17`) and deploys `app.jar` to Azure App Service when `AZURE_DEPLOY_ENABLED=true` or triggered manually.

---

## 2. Create Azure Resources (One Resource Group: `rg-rally-prod`)

Pick **one consistent region** allowed by your Azure for Students subscription (for example `Central India`, `Southeast Asia`, or `East US`) for all resources below.

### A. Azure Database for PostgreSQL Flexible Server
1. Search **Azure Database for PostgreSQL flexible servers** → **Create**.
2. Resource group: `rg-rally-prod`.
3. Server name: e.g. `rally-pg-prod` (remember full host `rally-pg-prod.postgres.database.azure.com`).
4. PostgreSQL version: **`16`** (cleanly supported by Spring Boot 3.4.2 / Flyway without version warnings).
5. Compute + storage: **Burstable → `Standard_B1ms`** (1 vCPU, 2 GiB RAM, 32 GiB storage — covered by the 12-month Azure for Students 750 hrs/mo free allowance).
6. Admin username / password: e.g. `rallyadmin` and a strong generated password (do **not** commit or share).
7. **Networking:** Enable **Allow public access from any Azure service within Azure to this server**. Temporarily add your own client IP only if inspecting from pgAdmin.
8. Once provisioned, open **Databases** → **+ Add** → create database **`rally`** (UTF8).

### B. Azure App Service (`B1` Linux, Java 17)
1. Search **Web App** → **Create**.
2. Resource group: `rg-rally-prod`, Name: e.g. **`rally-api`** (`rally-api.azurewebsites.net`).
3. Publish: **Code**, Runtime stack: **Java 17** (`Java SE`), Operating System: **Linux**.
4. Pricing plan: **Basic B1** (`1.75 GB RAM`, dedicated core — do not use Free `F1`).
5. After creation:
   - **Settings → Configuration → General settings**:
     - **Startup Command:** `java -jar /home/site/wwwroot/app.jar`
     - **Always On:** `On`
   - **Monitoring → Health check**:
     - Enable health check path: **`/actuator/health`**
   - **Settings → Environment variables → App settings**, add:

| Variable | Value |
|---|---|
| `SPRING_PROFILES_ACTIVE` | `prod` |
| `WEBSITES_PORT` | `8080` |
| `JWT_SECRET` | Strong random Base64 secret (`openssl rand -base64 48`, >= 32 decoded bytes) |
| `DATABASE_URL` | `jdbc:postgresql://<server>.postgres.database.azure.com:5432/rally?sslmode=require` |
| `DATABASE_USERNAME` | `<your-pg-admin-username>` |
| `DATABASE_PASSWORD` | `<your-pg-admin-password>` |
| `CORS_ALLOWED_ORIGINS` | `https://joinrally.dev,https://www.joinrally.dev` |
| `OAUTH2_FRONTEND_BASE_URL` | `https://joinrally.dev` |
| `AUTH_COOKIE_SECURE` | `true` |
| `AUTH_COOKIE_SAME_SITE` | `Lax` |
| `AUTH_COOKIE_DOMAIN` | `joinrally.dev` |
| `AUTH_EMAIL_VERIFICATION_MODE` | `auto` |
| `RESEND_API_KEY` | Your Resend API key (`re_...`) |
| `MAIL_FROM` | `Rally <noreply@joinrally.dev>` |
| `GOOGLE_CLIENT_ID` | Google OAuth Client ID |
| `GOOGLE_CLIENT_SECRET` | Google OAuth Client Secret |
| `CLOUDINARY_CLOUD_NAME` | Cloudinary cloud name |
| `CLOUDINARY_API_KEY` | Cloudinary API key |
| `CLOUDINARY_API_SECRET` | Cloudinary API secret |
| `LIVEKIT_URL` | `wss://<project>.livekit.cloud` |
| `LIVEKIT_API_KEY` | LiveKit API key |
| `LIVEKIT_API_SECRET` | LiveKit API secret |
| `GITHUB_API_TOKEN` | GitHub PAT for 5,000 req/hr repo metadata quota |

> Keep `rally_access_token`, `rally_refresh_token`, and `XSRF-TOKEN` Same-Site by mapping `api.joinrally.dev` before signing in from `joinrally.dev`. If testing on raw `*.azurewebsites.net` before DNS setup, temporarily clear `AUTH_COOKIE_DOMAIN` and add the `*.azurestaticapps.net` URL to `CORS_ALLOWED_ORIGINS` and `OAUTH2_FRONTEND_BASE_URL`.

### C. Azure Static Web Apps (Free Tier)
1. Search **Static Web App** → **Create**.
2. Resource group: `rg-rally-prod`, Name: `rally-web`, Hosting plan: **Free**.
3. Deployment source: **Other** (since `.github/workflows/frontend-ci-cd.yml` deploys prebuilt `dist/` directly via token).
4. Once created, open **Overview → Manage deployment token** and copy the token.

---

## 3. Configure GitHub Actions Secrets & Variables

In your GitHub repository → **Settings → Secrets and variables → Actions**:

**Repository Secrets:**
- `AZURE_STATIC_WEB_APPS_API_TOKEN` — Static Web App deployment token
- `AZURE_WEBAPP_PUBLISH_PROFILE` — Downloaded XML from App Service **Overview → Get publish profile**

**Repository Variables:**
- `AZURE_WEBAPP_NAME` — Exact App Service name (e.g. `rally-api`)
- `VITE_API_BASE_URL` — `https://api.joinrally.dev`
- `AZURE_DEPLOY_ENABLED` — `true`

---

## 4. Custom Domains, SSL & External Consoles (`joinrally.dev`)

### A. Name.com DNS Records
Disable **Auto-Renew** on `joinrally.dev` first so Year 2 is never billed unexpectedly, then add records in **My Domains → `joinrally.dev` → Manage DNS Records**:

1. **Frontend apex (`joinrally.dev`) & `www.joinrally.dev` → Azure Static Web Apps:**
   - In Static Web App → **Settings → Custom domains → + Add → Custom domain on other DNS**:
     - Add `joinrally.dev` (`TXT` validation record on `@` + `ANAME`/`ALIAS` on `@` pointing to `<your-swa>.azurestaticapps.net`).
     - Add `www.joinrally.dev` (`CNAME` on `www` pointing to `<your-swa>.azurestaticapps.net`).
2. **Backend (`api.joinrally.dev`) → Azure App Service:**
   - In App Service → **Settings → Custom domains → + Add custom domain**:
     - Hostname: `api.joinrally.dev`
     - TLS/SSL type: **App Service Managed Certificate** (free auto-renewing SSL).
     - Add the shown `CNAME` (`api` → `<your-webapp>.azurewebsites.net`) and `TXT` (`asuid.api` → App Service verification ID) in Name.com, validate, and bind the managed certificate.
3. **Email Verification & Reset (`noreply@joinrally.dev`) → Resend:**
   - In Resend Dashboard → **Domains → Add Domain → `joinrally.dev`**.
   - Add the `DKIM` (`TXT`) and `SPF` (`TXT`/`MX`) records Resend provides in Name.com DNS until Resend shows **Verified**.

### B. External Console Updates
- **Google Cloud Console (OAuth 2.0 Client):**
  - Authorized JavaScript origins: `https://joinrally.dev`
  - Authorized redirect URI: `https://api.joinrally.dev/login/oauth2/code/google`
- **Cloudinary Dashboard (Settings → Security):**
  - Ensure **Allow delivery of PDF and ZIP files** is enabled so teammates can open uploaded Workspace `.pdf` and `.zip` resources directly.

---

## 5. Cost Guardrails (`Azure for Students`)

- Set a **\$15 USD / ₹1,300 monthly budget alert** in Azure **Cost Management → Budgets** so credit burn stays predictable.
- If pausing the deployment between semesters or demos, scale the App Service Plan down to `F1` (`\$0/hr`) in **App Service Plan → Scale up** without deleting your configuration, custom domain, or database — and scale back to `B1` whenever live.
