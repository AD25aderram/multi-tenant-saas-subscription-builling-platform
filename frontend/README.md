# Billflow web app

React 19, TypeScript and Vite. The build is written to `src/main/resources/static`,
so Spring Boot serves the app and the API from the same origin.

## Commands

Needs Node 20.19+ or 22.12+.

```bash
cd frontend
npm ci
npm run dev      # http://localhost:5173, proxies /api and /payment to localhost:8080
npm run build    # type-check, then rebuild src/main/resources/static
```

`npm run build` empties `src/main/resources/static` first. Edit files here, never there.
Static files that must survive a build go in `frontend/public`.

## Backend settings that affect the app

| Variable | Why it matters |
|---|---|
| `APP_JWT_SECRET` | Required for sign-in. |
| `AUTH_COOKIE_SECURE` | Defaults to `true`. Set `false` only if your browser drops the cookies on `http://localhost`. |
| `APP_PUBLIC_URL` | Base address of password reset links. |
| `STRIPE_SECRET_KEY`, `STRIPE_WEBHOOK_SECRET` | Stripe onboarding and payment confirmation. |
| `EMAIL_ENABLED`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM` | Payment links and reset emails. Off by default. |

The Stripe and email links point at port 8080, so test those flows against the built app,
not the dev server.

## Where things are

| Path | Contents |
|---|---|
| `src/api` | One function per endpoint, CSRF header, session refresh |
| `src/pages` | Landing page and signed-out screens |
| `src/app` | Signed-in screens |
| `src/components/ui.tsx` | Shared form, table, dialog and status components |
| `src/router.ts` | Hash routing, so Spring needs no catch-all route |

## Rules to keep in step with the backend

- Which role sees which screen mirrors `SecurityConfiguration`. The server remains the
  authority; the app only hides what would be refused.
- The access panel and security statements on the landing page describe current backend
  behaviour. If that behaviour changes, change the text.
