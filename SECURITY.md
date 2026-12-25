# Security policy

SubPulse stores personal financial data, so we take security reports seriously.

- **Please do not open a public issue for vulnerabilities.** Use GitHub's private vulnerability reporting ("Security" tab → "Report a vulnerability").
- Include steps to reproduce, affected version/commit and impact. We aim to acknowledge within 72 hours.

Scope highlights: authentication (password, passkeys, sessions, rate limiting), Android app lock, pairing and App Sync v1 tokens, backup/restore, and the Docker image.

Operational advice for self-hosters: always serve over HTTPS (required for passkeys and public Android sync), keep the published port reachable only through your reverse proxy, make Nginx append `X-Forwarded-For`, keep `SETUP_TOKEN` secret until the password is set, and treat backups as sensitive. Exported settings may contain notification credentials and private calendar tokens. Revoke unused device tokens in Web settings.
