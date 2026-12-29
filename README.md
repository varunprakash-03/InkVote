# InkVote

[![CI](https://github.com/varunprakash-03/InkVote/actions/workflows/ci.yml/badge.svg)](https://github.com/varunprakash-03/InkVote/actions/workflows/ci.yml)

Face-verified online voting for small elections, such as a student council. Only people on the official voter list
can register. A voter proves on camera that they are present, reads about the candidates standing in their
constituency, and casts one secret vote. They get a receipt to check that it was counted. An admin runs the election
and can check the ballots for tampering.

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

- **Official voter list:** an admin uploads a CSV file. A person can register once, and only if their voter ID, name and
  constituency match the list.
- **Constituencies by state:** choose a state, then one of its constituencies. A small starter list for Tamil Nadu,
  Kerala and Karnataka is included, and admins add more.
- **Liveness check:** before voting, the voter turns their head in a random order. A photo cannot do that.
- **Voters** see only the candidates standing in their constituency.
- **Candidate pages** show the photo, party, party leader, symbol, constituency, manifesto, background, and past terms
  with the work done in each.
- **Admins** add constituencies, parties and candidates with their images, and can edit them until the election starts.
- **Results page:** after the election ends, voters see winners, vote shares and turnout for every constituency.
- **Vote receipt:** a code that shows whether a ballot is counted and unchanged, but not who it was for.

## Architecture

```mermaid
flowchart LR
    B[React app<br/>served by nginx] -->|JSON + JWT| S[Spring Boot API]
    S -->|photos, stored embedding| A[Face service<br/>YuNet + Facenet512]
    S --> P[(PostgreSQL)]
```

Casting a vote is one database transaction:

```mermaid
sequenceDiagram
    participant V as Voter
    participant API
    participant AI as Face service
    participant DB as PostgreSQL
    V->>API: POST /api/face/challenge
    API->>DB: Count the attempt, stop if locked
    API-->>V: Random head turns, such as left, centre, right
    V->>API: POST /api/face/verify (4 photos)
    API->>AI: Check each turn, and compare each photo with the stored embedding
    AI-->>API: verified
    API->>DB: Verified for 2 minutes
    V->>API: POST /api/elections/1/votes
    rect rgb(235, 240, 255)
        API->>DB: Lock the election, check it is ACTIVE
        API->>DB: Use up the face verification
        API->>DB: Insert participation (who voted)
        API->>DB: Insert ballot (what was voted)
        API->>DB: vote_count = vote_count + 1
    end
    API-->>V: 201 Created, with the receipt code
```

## Design decisions

| Problem | Solution |
|---|---|
| Voting twice, even with parallel requests | `UNIQUE (voter_id, election_id)` on `participation`. A test sends 10 votes at once and expects exactly one to count. |
| Voting as someone else | The voter comes from the signed token. No endpoint accepts a voter ID for voting. |
| Lost votes | One atomic `UPDATE` adds to the count, in the same transaction as the ballot. |
| Ballot secrecy | `participation` has no candidate and `ballot` has no voter. Neither has a timestamp, and their IDs are random, so rows cannot be matched by order. |
| Changed or deleted ballots | Each ballot stores an HMAC that covers the previous ballot's hash. The key is kept outside the database. |
| One person with several accounts | Registration must match one entry on the voter list, and each entry can be used once. The error never says which detail was wrong. |
| Holding up a photo of the voter | The server picks the head turns at random. The nose moves sideways when a real head turns, but stays in place on a flat photo, even a tilted one. |
| Showing a photo, then turning your own head | All four photos must match the registered face, not only the first. |
| Asking again until the turns suit a video | Asking for the turns is what uses up an attempt, and each set works once, for 60 seconds. Five failures lock it for 15 minutes. |
| Proving a vote was counted without proving who it was for | The receipt code is random. Only its hash is stored, inside the ballot's HMAC. Checking it needs no login and never shows the candidate. |
| Turnout that changes later | The size of the voter list is saved for each constituency when the election ends. |
| Replacing a face with a stolen password | A face can be registered once. Only an admin can reset it. |
| Early results | Nobody can read vote counts, not even an admin, until the election ends. |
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

Open http://localhost:5173 and log in with `ADMIN_VOTER_ID` and `ADMIN_PASSWORD` from `.env`.

1. Under **Voter list**, add yourself or upload a CSV file. The page has a sample to download.
2. Under **Elections**, create an election, add a party and two candidates in your constituency, and start it.
3. In another browser window, register with the same details, then register your face and vote.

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
| Backend: access rules, voter list, liveness rules, receipts, constituencies, parallel voting, lockout, tamper detection, database upgrade | `cd backend && ./mvnw verify` (needs Docker) |
| Face service: API and real models, including tilted photos as an attack | `cd ai-service && pytest` |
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
| POST | `/api/public/receipts/check` | open | Check a receipt: `{"code": "..."}` |
| POST | `/api/face/register` | voter | Upload a photo as `image` |
| POST | `/api/face/challenge` | voter | Get the head turns. Uses up an attempt |
| POST | `/api/face/verify` | voter | Upload four photos as `frames`: facing the camera, then one per turn |
| GET | `/api/elections/completed`, `/api/elections/{id}/results` | voter | Ended elections and their results |
| GET | `/api/elections/active` | voter | The active election, as a list |
| GET | `/api/elections/{id}/candidates` | voter | Profiles of candidates in the voter's constituency, without vote counts |
| POST | `/api/elections/{id}/votes` | voter | Vote: `{"candidateId": 1}`. Returns the receipt code once |
| GET | `/api/admin/stats` | admin | Totals |
| GET, POST | `/api/admin/elections` | admin | List or create elections |
| POST | `/api/admin/constituencies` | admin | Add a constituency to a state |
| GET, POST | `/api/admin/voter-roll` | admin | Search the voter list, or add one person |
| POST | `/api/admin/voter-roll/import` | admin | Upload a CSV as `file`. Saves every row or none |
| DELETE | `/api/admin/voter-roll/{id}` | admin | Remove someone who has not registered |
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

- **The liveness check stops photos, not every attack.** There are 8 possible orders of turns, so a recorded video has a
  1 in 8 chance each time. A live deepfake or a good mask could also pass. Face registration has no liveness check.
- **Registration relies on details others may know.** Someone who knows a voter's ID, name and constituency could
  register before them. A real system would confirm by post, phone or in person.
- **The voter list is only as good as its source.** The app trusts the admin, who can also change it during an election.
- **Candidate details are not verified.** Voters see what the admin entered, and the page says so.
- **Small constituencies weaken secrecy.** If only one person votes in a constituency, its result reveals their vote
  to everyone who can read the results.
- **A receipt weakens secrecy against the database administrator.** Someone with database access who is also shown a
  voter's code could find that ballot. Voters should keep the code private.
- **Secrecy depends on the database administrator.** The API and the tables do not link voters to ballots, but
  PostgreSQL's internal transaction IDs and logs could.
- **Tamper-evident, not tamper-proof.** Someone with both the database and the HMAC key could rebuild the chain.
  Publishing the final hash when the election ends would expose later changes.
- **Embeddings are not encrypted.** They are biometric data, and a real system would encrypt them and let voters
  delete them.
- **Login attempts are not limited**, and a token stays valid for up to one hour after logout.
- **The login token is kept in `localStorage`**, where an XSS bug could read it. An HttpOnly cookie would be safer.
- **There are no automated browser tests.** CI covers the API, the face service and a full-stack smoke test.
