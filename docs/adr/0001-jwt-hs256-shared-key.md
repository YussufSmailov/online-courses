# ADR 0001: JWT signed with HS256 and one shared key

- Status: accepted
- Date: 2026-12-10
- Author: Edige (Security lead)

## Context

Four services sit behind one gateway. Each service must know who the caller is and which roles they have,
without calling identity-service on every request (that would make identity-service a single point of
failure and add a network hop to every call). We need a stateless token that any service can check alone.
The project runs with `docker compose up` on one machine, has no key-management infrastructure,
and has to be explained in a short defense.

## Decision

- identity-service issues a JWT access token at login: `sub` = user id, `email`, `roles`, `iss`, `iat`, `exp`.
- The token is signed with **HS256** (HMAC-SHA256) using one secret from the `JWT_SECRET` environment variable.
  The same variable is given to every service and to the gateway.
- Every service validates the token itself with Spring Security OAuth2 Resource Server
  (`NimbusJwtDecoder`, configured once in `common/security`): signature, algorithm = HS256 only,
  `exp`, `iss`. Roles from the token drive `@PreAuthorize`; the user id from `sub` drives ownership checks.
- Lifetime 1 hour, no refresh token.
- The secret must be at least 32 bytes (256 bits); the service fails to start otherwise.

## Alternatives considered

**RS256 (RSA key pair).** identity-service signs with a private key; other services verify with the public
key, usually fetched from a JWKS endpoint (`/.well-known/jwks.json`).
Better: a service that is broken into can read tokens but cannot *create* them, and keys can be rotated
by publishing a new public key. Worse for us: key pair generation and storage, a JWKS endpoint, and every
service depending on identity-service at start-up (or a copied public key) — more moving parts than this
project needs.

**Opaque tokens + introspection** (each request asks identity-service "is this token valid?").
Instant revocation, but identity-service is called on every request and becomes a bottleneck and a single
point of failure. Rejected.

**Server-side sessions.** Not stateless, needs sticky sessions or a shared session store. Rejected.

## Consequences

- Simple: one environment variable, no extra infrastructure, validation code shared through `common`.
- Every service that holds `JWT_SECRET` can technically **mint** tokens, not only verify them.
  The secret must stay out of git (only `.env`, which is git-ignored; `.env.example` holds a demo value)
  and must be different in any real deployment. If it leaks, every token can be forged until the secret is
  changed in all services at once.
- Rotating the key means restarting all services together; all old tokens become invalid.
- Tokens cannot be revoked: a blocked user or a removed role takes effect at the next login,
  at most 1 hour later. Acceptable for this project; a refresh token with a short access token or a
  deny-list would fix it.
- Moving to RS256 later touches only the encoder in identity-service and the decoder bean in `common`;
  controllers and `@PreAuthorize` rules stay the same.
