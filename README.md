# Course Waitlist

Enroll, drop and FIFO waitlist promotion for **one** course offering. Plain Java, in-memory store, small CLI.
No starter project was given, so this is the "small service or CLI" fallback from the brief.

- Design: [docs/DESIGN.md](docs/DESIGN.md)
- Decisions and who made them: [docs/DECISIONS.md](docs/DECISIONS.md)

## Rules (short version)

- A learner has a numeric id (1, 2, 3… given out on registration), a name, a date of birth and a subscription.
  The id is the key; names can repeat.
- A learner is eligible if they have a subscription **and** are 18 or older today.
- Free seat → enrolled. Full → added to the back of the waitlist. Asking twice changes nothing.
- Ineligible learners are rejected and never join the waitlist. A learner who *lost* eligibility is told so
  and keeps whatever place they hold.
- Drop an enrolled learner → the earliest waitlisted learner who is *still* eligible gets the seat.
  Anyone ahead of them who is no longer eligible is **removed** from the waitlist (skip-and-remove).
- Drop a waitlisted learner → they leave the waitlist. Drop anyone else → `NOT_ENROLLED`, nothing changes.

## Setup

Needs JDK 21+ and Maven 3.9+. (Built and tested with JDK 25 and Maven 3.9.12.)

## Run the tests

```
mvn test
```

98 tests: learner model and eligibility (including the 18th birthday), learner registration, enroll/drop/promotion,
CLI, and concurrency tests that run 20 times each.

## Run the CLI

```
mvn -q package -DskipTests
java -cp target/classes com.example.waitlist.cli.Main 2      # 2 = capacity (default 2)
```

Commands, one per line:

```
learner <name…> <yyyy-mm-dd> <yes|no>   register (date of birth, has subscription) → prints the new id
subscription <id> <yes|no>
enroll <id>
drop <id>
status
help
quit
```

Example (piped in; run on 2026-12-14, so the ages shown are as of that day; the rest of the output is the same
on any later date):

```
$ printf '%s\n' "learner Ana Lopez 2000-01-01 yes" "learner Ana Lopez 1995-07-20 yes" "learner Ben 1990-05-05 yes" \
    "learner Eve 2008-12-14 yes" "learner Kid 2012-01-01 yes" "enroll 5" "enroll 1" "enroll 2" "enroll 3" "enroll 4" \
    "subscription 3 no" "enroll 3" "drop 1" "status" quit | java -cp target/classes com.example.waitlist.cli.Main 2
course-1, capacity 2. Type 'help' for commands.
SAVED: registered Ana Lopez (#1), age 26, subscription yes
SAVED: registered Ana Lopez (#2), age 31, subscription yes
SAVED: registered Ben (#3), age 36, subscription yes
SAVED: registered Eve (#4), age 18, subscription yes
SAVED: registered Kid (#5), age 14, subscription yes
PREREQUISITE_NOT_MET: Kid (#5) does not meet the prerequisite: must be 18 or older (age 14)
ENROLLED: Ana Lopez (#1) enrolled (1/2 seats)
ENROLLED: Ana Lopez (#2) enrolled (2/2 seats)
WAITLISTED: Ben (#3) is at position 1 on the waitlist
WAITLISTED: Eve (#4) is at position 2 on the waitlist
SAVED: Ben (#3) subscription set to no
PREREQUISITE_NOT_MET: Ben (#3) does not meet the prerequisite: no active subscription (still on the waitlist; removed if still ineligible when they reach the front)
DROPPED: Ana Lopez (#1) dropped; promoted Eve (#4); removed from waitlist (prerequisite no longer met): Ben (#3)
capacity 2 | enrolled [Ana Lopez (#2), Eve (#4)] | waitlist []
```

## Code layout

```
src/main/java/com/example/waitlist/
  domain/       Learner (entity), EligibilityRule, CourseOffering (seats + Queue waitlist)
  repository/   LearnerRepository (hands out ids), OfferingRepository + in-memory versions
  service/      LearnerService, EnrollmentService (rules + the lock), results, Outcome, OfferingSnapshot
  cli/          Main
src/test/java/com/example/waitlist/   tests, same packages
```

## Limitations and follow-up risks

- **In-memory only.** Restarting loses everything. A database needs one transaction per enroll/drop with a row
  lock (or version column) on the offering, unique `(offering, learner)` constraints, and sequences for learner
  ids and queue order.
- **One lock per offering.** Every request is serialised. Fine for one course, not for a whole catalogue.
- **Enrolled learners are not re-checked.** Losing a subscription after enrolling does not remove the seat.
- **Removed learners are only reported in the drop result.** Nobody tells them they lost their place.
- **Eligibility reads two fields separately.** A subscription change can land between reading the subscription
  and the age; each value is valid on its own, so the result is still a possible real outcome.
- **No rename or date-of-birth correction.** Only the subscription can be changed after registering.
- **No waitlist limit.** The waitlist duplicate check is a linear scan; fine for course-sized lists.
- **The concurrency tests are probabilistic.** Each runs 20 times. With the lock removed, about a third of the 60
  runs fail, so they do catch races, but a pass is evidence, not proof.
