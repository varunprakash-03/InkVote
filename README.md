# InkVote

[![CI](https://github.com/varunprakash-03/InkVote/actions/workflows/ci.yml/badge.svg)](https://github.com/varunprakash-03/InkVote/actions/workflows/ci.yml)

Face-verified online voting for small elections, such as a student council. A voter logs in, proves who they are with
a live photo, reads about the candidates standing in their constituency, and casts one secret vote. An admin runs the election and can check the ballots for tampering.

The name comes from the ink put on a voter's finger in Indian elections: it shows that you have voted, and stops you
from voting twice.

This is a portfolio project. It is not suitable for public elections. See [Known limitations](#known-limitations).

![Candidate profile, ballot, voter dashboard and election results, with sample data](docs/screenshots.png)

| Folder | Contents |
|---|---|
| [`backend`](backend) | Spring Boot 4 API, Java 21, PostgreSQL schema with Flyway |
| [`frontend`](frontend) | React 19 app for voters and admins |
| [`ai-service`](ai-service) | FastAPI service for face detection and matching, with [measured accuracy](ai-service#accuracy) |

## Features

- **Voters** choose their constituency when they register, and see only the candidates standing there.
- **Candidate pages** show the photo, party, party leader, symbol, constituency, manifesto, background, and past terms
  with the work done in each.
- **Admins** add constituencies, parties and candidates with their images, and can edit them until the election starts.
- **Results** are listed per constituency, and only after the election ends.

## Architecture

```mermaid
flowchart LR
    B[React app<br/>served by nginx] -->|JSON + JWT| S[Spring Boot API]
    S -->|photo, stored embedding| A[Face service<br/>YuNet + Facenet512]
    S --> P[(PostgreSQL)]
```

Casting a vote is one database transaction:

```mermaid
sequenceDiagram
    participant V as Voter
    participant API
    participant AI as Face service
    participant DB as PostgreSQL
    V->>API: POST /api/face/verify (photo)
    API->>DB: Count the attempt, stop if locked
    API->>AI: Compare photo with stored embedding
    AI-->>API: match
    API->>DB: Verified for 2 minutes
    V->>API: POST /api/elections/1/votes
    rect rgb(235, 240, 255)
        API->>DB: Lock the election, check it is ACTIVE
        API->>DB: Use up the face verification
        API->>DB: Insert participation (who voted)
        API->>DB: Insert ballot (what was voted)
        API->>DB: vote_count = vote_count + 1
    end
    API-->>V: 201 Created
```

## Design decisions

| Problem | Solution |
|---|---|
| Voting twice, even with parallel requests | `UNIQUE (voter_id, election_id)` on `participation`. A test sends 10 votes at once and expects exactly one to count. |
| Voting as someone else | The voter comes from the signed token. No endpoint accepts a voter ID for voting. |
| Lost votes | One atomic `UPDATE` adds to the count, in the same transaction as the ballot. |
| Ballot secrecy | `participation` has no candidate and `ballot` has no voter. Neither has a timestamp, and their IDs are random, so rows cannot be matched by order. |
| Changed or deleted ballots | Each ballot stores an HMAC that covers the previous ballot's hash. The key is kept outside the database. |
| Guessing at face verification | An attempt is counted before the comparison, so parallel requests cannot get around the limit. Five failures lock it for 15 minutes. |
| Replacing a face with a stolen password | A face can be registered once. Only an admin can reset it. |
| Early results | Vote counts are never sent to voters. Admins can read results only after the election ends. |
| Voting in another constituency | The API compares the candidate's constituency with the voter's own before it accepts a vote. |
| Changing a candidate during voting | Parties and candidates are locked once the election starts. |
| Unsafe image uploads | Candidate and symbol images must decode as JPEG or PNG. They are resized and encoded again, which also removes hidden data such as GPS location. |
| Stored voter photos | A voter's photos are never saved, only the embedding (512 numbers). |

**Trade-off:** the hash chain needs an order, so votes in one election are saved one at a time under a row lock. That
is fine at this scale. A national system would need one chain per polling station.

## Run it

You need Docker.

```bash
git clone https://github.com/varunprakash-03/InkVote.git
cd InkVote
cp .env.example .env        # then replace every CHANGE_ME
docker compose up --build   # the first build takes several minutes
```

Open http://localhost:5173 and log in with `ADMIN_VOTER_ID` and `ADMIN_PASSWORD` from `.env`. Add a
constituency, create an election, add a party and two candidates in that constituency, and start it. Then register as a
voter in another browser window.

To work on the frontend with live reload, stop its container and run it with Node 22:

```bash
docker compose stop frontend
cd frontend
npm ci
npm run dev
```

## Tests and CI

| Check | Run locally |
|---|---|
| Backend: access rules, constituencies, parallel voting, lockout, tamper detection, database upgrade | `cd backend && ./mvnw verify` (needs Docker) |
| Face service: API and real models | `cd ai-service && pytest` |
| Frontend: lint and build | `cd frontend && npm run lint && npm run build` |
| Full stack: website, API, database and face service together | `python scripts/smoke_test.py http://localhost:5173` |

GitHub Actions runs all of these on every pull request and every push to `main`, plus a scan for leaked secrets. The
smoke test creates an election and a voter, so use a test database. It reads `ADMIN_PASSWORD` from the environment.

## API

Errors use the RFC 9457 format: `{"status": 409, "title": "Conflict", "detail": "You have already voted in this election"}`.

| Method | Path | Access | Purpose |
|---|---|---|---|
| POST | `/api/auth/register`, `/api/auth/login` | open | Create an account, get a token |
| GET | `/api/public/constituencies`, `/api/public/images/{id}` | open | Constituency list, candidate and symbol images |
| GET | `/api/voter/status` | voter | Constituency, face and voting status |
| POST | `/api/face/register`, `/api/face/verify` | voter | Upload a photo as `image` |
| GET | `/api/elections/active` | voter | The active election, as a list |
| GET | `/api/elections/{id}/candidates` | voter | Profiles of candidates in the voter's constituency, without vote counts |
| POST | `/api/elections/{id}/votes` | voter | Vote: `{"candidateId": 1}` |
| GET | `/api/admin/stats` | admin | Totals |
| GET, POST | `/api/admin/elections` | admin | List or create elections |
| POST | `/api/admin/constituencies` | admin | Add a constituency |
| POST | `/api/admin/images` | admin | Upload a photo or symbol as `image`, get its ID |
| GET | `/api/admin/elections/{id}` | admin | Parties and candidates |
| POST | `/api/admin/elections/{id}/parties`, `.../candidates` | admin | Only before the election starts |
| PUT | `.../parties/{partyId}`, `.../candidates/{candidateId}` | admin | Only before the election starts |
| DELETE | `.../candidates/{candidateId}` | admin | Only before the election starts |
| POST | `/api/admin/elections/{id}/start`, `.../end` | admin | One election can be active at a time |
| GET | `/api/admin/elections/{id}/results` | admin | Per constituency, only after the election ends |
| GET | `/api/admin/elections/{id}/audit` | admin | Recompute the hash chain and all totals |
| DELETE | `/api/admin/voters/{voterId}/face` | admin | Let a voter register their face again |

## Known limitations

- **No liveness check.** A good photo or video of the voter may pass face verification.
- **Anyone can register.** There is no official voter list, so one person could create several accounts.
- **Voters pick their own constituency.** Nothing checks their address.
- **Candidate details are not verified.** Voters see what the admin entered, and the page says so.
- **Small constituencies weaken secrecy.** If only one person votes in a constituency, its result reveals their vote.
- **Secrecy depends on the database administrator.** The API and the tables do not link voters to ballots, but
  PostgreSQL's internal transaction IDs and logs could.
- **Tamper-evident, not tamper-proof.** Someone with both the database and the HMAC key could rebuild the chain.
  Publishing the final hash when the election ends would expose later changes.
- **Embeddings are not encrypted.** They are biometric data, and a real system would encrypt them and let voters
  delete them.
- **Login attempts are not limited**, and a token stays valid for up to one hour after logout.
- **The login token is kept in `localStorage`**, where an XSS bug could read it. An HttpOnly cookie would be safer.
- **There are no automated browser tests.** CI covers the API, the face service and a full-stack smoke test.
