# Security policy

## Supported versions

Only the latest release gets fixes. Update before reporting.

## Reporting a vulnerability

Please don't open a public issue. Use **Report a vulnerability** on the [Security tab](https://github.com/P6g9YHK6/pipepipe-ttrss/security/advisories/new) instead, so it stays private until a fix is out.

Include the plugin, PipePipe and Tiny Tiny RSS versions, and steps to reproduce. I'll reply within a few days.

## Scope

Things that matter most:

- The Tiny Tiny RSS and proxy passwords: sent anywhere but the configured server, or written to logs and error reports
- Articles that make the plugin do something else than list a YouTube video or mark it as read
- Anything that changes or deletes feeds in Tiny Tiny RSS without being asked to

Out of scope: the passwords being readable in PipePipe's settings and in its backups (PipePipe stores plugin settings as plain text, use an app password), other plugins (they all run with the rights of PipePipe), and attacks that need root or an unlocked phone.

🐤
