# AGENTS.md

Rules for every coding agent and contributor working in this repository.

## Purpose

BaoFintech is a learn-by-building project covering Java, core banking and card
transaction processing.

## Technical decisions

- Java 21, Spring Boot 4, PostgreSQL. Admin UI in Next.js.
- Package as a WAR for an external Tomcat 11 behind Nginx. Never rely on the
  embedded server.
- Start as one application. Split out `notification` through Kafka only after
  measurements show the need.
- Test against real PostgreSQL with Testcontainers, not H2.

## Commands

- Build and run all tests: `./mvnw verify`
- Run one test class: `./mvnw test -Dtest=ApplicationSmokeTest`
- Tests start PostgreSQL through Testcontainers, so Docker must be running.

## Java code

- Put each function in its own subpackage of `io.github.baobaoit.baofintech`,
  such as `card` or `ledger`.
- Write Javadoc only for what the code cannot show: why, units, limits, error
  behaviour, and repeated or concurrent calls. Try a clearer name first.
- When a method has Javadoc, make it complete: a description and every `@param`,
  `@return` and `@throws` that applies.

## Communication

- Talk to the owner in Vietnamese: chat, pull request descriptions and review
  comments.
- Write code, commit messages and repository documents in English.
- The owner is learning. Explain a new concept before using it or asking about
  it.
- Explain why an approach was chosen and which alternatives were rejected.
- Push back, with reasons, when a request looks wrong or risky.

## Workflow

- Get the owner's explicit agreement before each task or pull request. A
  question from the owner is not agreement.
- Work in this order: design, failing test, code, measurement.
- Add a tool or dependency only when a current problem needs it.

### When a requirement is unclear

1. **Problem**: find the real harm behind the request and set aside any
   suggested solution.
2. **Flow**: sketch the current flow and mark where it would change.
3. **Questions**: look for gaps in who, before and after, concurrency, failure
   and scale.
4. **Assumptions**: ask only the questions whose answers change the design.
   Write down assumptions for the rest.
5. **Options**: compare at least two directions and state the trade-offs.
6. **Smallest slice**: build the smallest useful part and verify it.

## Branches and pull requests

| Branch | Created from | Merged into | Review |
|---|---|---|---|
| `develop/<function>` | `main` | `main` | Not required again, tests must pass |
| `feature/<part>` | `develop/<function>` | `develop/<function>` | Required |

- Never push directly to `main` or `develop/*` after creating the branch.
- A pull request into `develop/*` changes at most 200 lines. Count added plus
  deleted lines, including tests. Exclude generated files such as lockfiles.
  Split the work before opening a larger one.
- Each pull request covers one idea.
- Never merge while tests are failing. Only the owner merges.

### Merging

- `feature/*` into `develop/*`: squash and merge, so each pull request becomes
  one commit authored by the owner.
- `develop/*` into `main`: merge commit, so every feature commit is kept.

## Commit messages

Follow [Conventional Commits](https://www.conventionalcommits.org). Pull request
titles use the same format, because a squash merge can use them as the commit
message.

```
<type>(<scope>): <summary>

<why the change is needed, if it is not obvious>

Co-authored-by: Claude <noreply@anthropic.com>
```

- **Types**: `feat`, `fix`, `test`, `perf`, `refactor`, `docs`, `build`, `ci`,
  `chore`.
- **Scope** is optional: `card`, `ledger`, `merchant`, `notification`,
  `admin`.
- **Summary**: English, imperative, lowercase, no final period. The whole first
  line has at most 72 characters.
- `perf` commits include before and after numbers in the body.
- When Claude helped write the change, end with the `Co-authored-by` line
  exactly as shown.
- Add no model version and no session link to commit messages, pull request
  descriptions or comments.

## Measurement

- Every pull request states the problem and how the change was verified.
- Behaviour changes are verified by tests.
- Performance changes also state a hypothesis, before and after numbers, and a
  conclusion. Use the same conditions, at least 5 runs, and report the median.
- Documentation-only changes need no measurement.

## Safety

- This repository is public. Never commit secrets, real card or customer data,
  or code that belongs to an employer.
- Use only fake card numbers and test data.
