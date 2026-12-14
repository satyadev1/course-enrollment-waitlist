# Course Waitlist — Design

## What and why

Enroll, drop and FIFO waitlist promotion for one course offering, as an assessment exercise. No starter
project was provided, so this is a small Java service with an in-memory store and a thin CLI. The focus
is correct capacity and queue behaviour, not features.

Out of scope: frontend, HTTP API, course catalogue, several offerings, payments, identity, a database,
deployment, configurable rules.

## Assumptions

**Learners.** A learner has a numeric **id** (1, 2, 3…, given out by the store when the learner is first
saved, like a Hibernate generated id), a **name**, a **date of birth** and a **subscription** flag. The id is
the unique key: two learners can share a name, never an id. Age is not stored; it is worked out from the date
of birth on the current day.

**Prerequisite.** Eligible = `hasSubscription && age >= 18` (age on today's date). Both are needed.
- Checked when a learner asks to enroll, whether they would get a seat or a waitlist place.
- Checked again during promotion, against the learner's *current* record, because a subscription can be
  changed while they wait (`LearnerService.setSubscription`).
- Not re-checked for learners who are already enrolled: a lapsed learner keeps their seat.
- Ineligible learners never join the waitlist.

**Waitlist policy: skip and remove.** When a seat opens, the head of the queue is checked:
- eligible → gets the seat, promotion stops;
- not eligible → taken off the waitlist (and listed in the drop result), next learner checked.

If nobody eligible is left, the seat stays open. A removed learner can ask again later and is treated as a
new request (free seat, or the back of the queue). There is no delete-learner operation; if a lookup ever
comes back empty it counts as ineligible.

**Drop.** Enrolled → seat freed and promotion runs (`DROPPED`). Waitlisted → leaves the waitlist, no
promotion (`LEFT_WAITLIST`). Anything else, including a second drop → `NOT_ENROLLED`, no change.

**Other.** Capacity is fixed and at least 1. A missing (null) learner id is `INVALID_REQUEST`. A blank name,
a missing date of birth or one in the future is `INVALID_LEARNER`, and nothing is saved.

## Service boundary

| Package | Types | Job |
|---|---|---|
| `domain` | `Learner`, `EligibilityRule`, `CourseOffering` | data + the rule, no request-level locking |
| `repository` | `LearnerRepository`, `OfferingRepository` + `InMemory…` versions (`ConcurrentHashMap`) | storage seam; the learner store hands out ids |
| `service` | `LearnerService`, `EnrollmentService`, `LearnerResult`, `EnrollmentResult`, `Outcome`, `OfferingSnapshot` | all rules, ordering, the lock |
| `cli` | `Main` | stdin/stdout wrapper |

`LearnerService(learners, clock)`:
- `LearnerResult register(String name, LocalDate dateOfBirth, boolean hasSubscription)`: `SAVED` with the new id, or `INVALID_LEARNER`
- `LearnerResult setSubscription(Long id, boolean hasSubscription)`: `SAVED`, `UNKNOWN_LEARNER` or `INVALID_REQUEST`

`EnrollmentService(offerings, learners, offeringId, clock)`:
- `EnrollmentResult enroll(Long learnerId)`
- `EnrollmentResult drop(Long learnerId)`
- `OfferingSnapshot status()`: capacity, enrolled ids, waitlist ids in order (copies)

`EnrollmentResult` = `outcome`, `learnerId`, `message`, `promotedLearnerId` (or null),
`removedFromWaitlist`, `waitlistPosition` (1-based, 0 if n/a). Messages name learners as `Ana Lopez (#1)`.
Expected outcomes are returned, not thrown; exceptions are only for programming errors (such as capacity 0,
or a `Learner` built with a blank name directly).

**Enroll checks, in order** (first match wins):

1. null id → `INVALID_REQUEST`
2. not in the learner store → `UNKNOWN_LEARNER`
3. not eligible → `PREREQUISITE_NOT_MET` (the message says which part failed, and whether they still hold a seat or waitlist place)
4. already enrolled → `ALREADY_ENROLLED`
5. already waitlisted → `ALREADY_WAITLISTED`
6. free seat → `ENROLLED`
7. otherwise → `WAITLISTED` with position

Eligibility comes before the duplicate checks (the engineer's decision): a learner who has lost eligibility is
told why, even if they already hold a place. Nothing changes: they keep the seat, or stay queued; they are
removed only if they are still ineligible when promotion reaches them at the front.

## Data

`Learner` is a mutable class, modelled on a Hibernate entity: `Long id` (null until saved), `String name`,
`LocalDate dateOfBirth`, `boolean hasSubscription`. All getters and setters are `synchronized`. `getAge(today)`
is derived, never stored. Equality is by id only, with a constant hash code, so changing a name or subscription
never changes which learner it is.

`CourseOffering` holds `capacity`, `Set<Long> enrolled` (`LinkedHashSet`) and `Queue<Long> waitlist`
(`ConcurrentLinkedQueue`, FIFO). The queue is thread-safe per call, but the offering as a whole isn't:
enrolling spans several calls. The waitlist duplicate check is `Queue.contains` (a linear scan), which is fine
at course size.

## Invariants

1. enrolled count ≤ capacity
2. nobody is both enrolled and waitlisted
3. nobody is on the waitlist twice
4. if anyone is waiting, every seat is taken
5. everyone was eligible when they were enrolled or added to the waitlist
6. a rejected request changes nothing

Number 4 holds because people only join the waitlist when the offering is full, seats only open through a
drop, and every drop runs promotion. The tests check 1–4 after every step (`Invariants.check`).

## Concurrency and persistence

- One non-fair `ReentrantLock` in `EnrollmentService`. `enroll`, `drop` and `status` each run fully inside
  it, and promotion happens inside the same lock as the drop that freed the seat.
- A thread-safe queue alone isn't enough: each operation reads capacity, the enrolled set and the queue
  together, so without the lock two learners could take the last seat. (The tests fail if the lock is
  removed, with the `ConcurrentLinkedQueue` in place.)
- Learners are changed outside the offering lock (through `LearnerService`), so `Learner`'s getters and
  setters are `synchronized`. The eligibility check reads the subscription and the age in two separate calls;
  an update can land between them, but each value is valid on its own, so the decision is still one a real
  sequence of events could produce.
- The learner store's `save` is `synchronized`, so one new learner can't be given two ids.
- Today's date comes from an injected `java.time.Clock` (system clock in the CLI, a fixed date in tests), so
  the 18th-birthday boundary is tested exactly.
- In-memory only. With a database, the lock would become one transaction per operation with a row lock on
  the offering (`SELECT … FOR UPDATE`) or a version column, unique `(offering_id, learner_id)` constraints,
  a sequence for learner ids and another for queue order.

## CLI

`java -cp target/classes com.example.waitlist.cli.Main [capacity]` (default 2). Commands:
`learner <name…> <yyyy-mm-dd> <yes|no>` (registers and prints the new id), `subscription <id> <yes|no>`,
`enroll <id>`, `drop <id>`, `status`, `help`, `quit`. Each result prints as `OUTCOME: message`. Bad input
prints a `usage:` or `error:` line and changes nothing. There is no prompt character, so piped output
stays clean.

## Tests

| Brief item | Covered by |
|---|---|
| available capacity | `enrollsWhileSeatsRemain` |
| full capacity | `waitlistsWhenFull` |
| duplicate requests | `duplicateEnrollWhileEnrolled`, `duplicateEnrollWhileWaitlisted`, `sameLearnerRacesWithItself` |
| FIFO promotion | `dropPromotesEarliestWaitlisted`, `promotionIsFifoAcrossDrops` |
| prerequisite failure | `EligibilityRuleTest` (incl. 18th birthday today / tomorrow), `underageRejected`, `eighteenTodayCanEnroll`, `noSubscriptionRejected`, `ineligibleNeverJoinsWaitlist` |
| lost eligibility | `enrolledLearnerWhoLostSubscriptionGetsPrerequisiteNotMet`, `waitlistedLearnerWhoLostSubscriptionGetsPrerequisiteNotMet`, `lapsedLearnerBehindAnEligibleOneStaysQueued` |
| ineligible at the head | `ineligibleHeadIsSkippedAndRemoved`, `allWaitingIneligibleLeavesSeatOpen`, `removedLearnerCanRejoinAtBack` |
| invalid enroll requests | `invalidIds` |
| invalid / repeated drops | `repeatedDropIsNotEnrolled`, `dropOfUnknownOrInvalid`, `waitlistedLearnerLeaves` |
| learners and ids | `LearnerTest` (derived age, equality by id), `LearnerServiceTest` (ids 1, 2, 3; same name different ids; bad data saves nothing) |
| concurrency | `EnrollmentConcurrencyTest` (3 tests × 20 runs) |
| CLI | `MainTest` |

## Approaches considered

| | Approach | Trade-off | Decision |
|---|---|---|---|
| A | one `CourseOffering` class owning the state and the lock | fewest files, but no storage seam | AI's recommendation, **not chosen** |
| B | layered: domain + repository interfaces with in-memory versions + service | more files; clear boundary and an obvious place for a DB later | **chosen by the engineer** |
| C | lock-free: immutable snapshots swapped with compare-and-set | no locks, but retry loops; a retried promotion could run the eligibility check twice | rejected |

## Known limitations

See the README: in-memory only, one lock for everything, enrolled learners not re-checked, removed learners
not notified, no way to rename a learner or correct a date of birth.
