# Decisions

Every decision made on this project, who made it, and why: the behaviour rules, the code-level choices (such as
which collections), and the clarifying questions. More detail is in [DESIGN.md](DESIGN.md).

How "Decided by" reads:
- **Engineer**: the person doing the assessment decided it when asked.
- **Engineer, confirmed after v1**: the AI picked it in the first version; the engineer was asked about it
  afterwards and kept it.
- **Engineer, changed after v1**: asked afterwards, the engineer chose differently, and the code was changed.
- **AI**: an AI call the engineer approved as part of a design, but was not asked about one by one.

## Behaviour rules

| # | Decision | Options considered | Decided by | Why | Where |
|---|---|---|---|---|---|
| 1 | Eligible = subscription **AND** age | AND, OR | Engineer | both conditions are required | `EligibilityRule` |
| 2 | Age limit is `>= 18`, on today's date | `> 18` (as first written), `>= 18` | Engineer (edited own wording) | 18 counts as an adult | `EligibilityRule.MIN_AGE` |
| 3 | Ineligible learner at the head of the waitlist is **skipped and removed** | skip and remove, skip but keep their place | Engineer (AI's suggestion) | the waitlist only holds people who were eligible when last checked | `EnrollmentService.drop` |
| 4 | Ineligible learners are rejected at enroll, never waitlisted | reject, let them wait and re-check | Engineer, confirmed after v1 | the brief says *eligible* learners join the waitlist | `EnrollmentService.enroll` |
| 5 | An enrolled learner who loses eligibility **keeps the seat**; only waiting learners are re-checked | keep the seat, remove and promote | Engineer, confirmed after v1 | removing enrolled learners is outside the slice | `EnrollmentService.drop` |
| 6 | **Eligibility is checked before the duplicate checks** | duplicates first (v1), eligibility first | **Engineer, changed after v1** | a learner who lost eligibility is told why, even if they hold a place; nothing about their place changes | `EnrollmentService.enroll` |
| 7 | Drop a waitlisted learner = they leave the waitlist | allowed, enrolled only | Engineer, confirmed after v1 | a learner can give up their place | `EnrollmentService.drop` |
| 8 | A repeated drop returns `NOT_ENROLLED`, nothing changes | `NOT_ENROLLED`, silent success | Engineer, confirmed after v1 | repeat drops must not corrupt state, and the caller should know | `EnrollmentService.drop` |
| 9 | A removed learner who becomes eligible again is a new request (free seat, or back of the queue) | new request, old place back, not allowed | Engineer, confirmed after v1 | no hidden "old position" state to keep | `EnrollmentService.enroll` |
| 10 | Capacity is fixed when the offering is created | fixed, can change | Engineer, confirmed after v1 | changing it needs rules for who loses a seat | `CourseOffering` |
| 11 | In-memory only; a restart starts empty | in-memory, save to a file | Engineer, confirmed after v1 | the brief allows it and says not to add a database | `repository/` |
| 12 | Expected outcomes are returned as results, not thrown | results, exceptions | Engineer, confirmed after v1 | "already enrolled" and similar are normal answers | `EnrollmentResult`, `Outcome` |

## Code and build

| # | Decision | Options considered | Decided by | Why | Where |
|---|---|---|---|---|---|
| 13 | Java + Maven | Java, Python, TypeScript | Engineer (AI's suggestion) | installed, and the engineer's everyday language | `pom.xml` |
| 14 | Service + small CLI | service + CLI, HTTP REST, tests only | Engineer (AI's suggestion) | the brief's fallback when there's no starter project | `cli/Main` |
| 15 | **Layered** structure (domain / repository / service / cli) | A: one class + lock (**AI's pick**), B: layered, C: lock-free | Engineer (**rejected AI's pick**) | clear service boundary and an obvious place for a database later | `repository/` |
| 16 | One `ReentrantLock` per offering + concurrency tests | lock + test, single-threaded | Engineer (AI's suggestion) | simplest way to make capacity and promotion safe; the tests fail without the lock | `EnrollmentService` |
| 17 | Compile for Java 21 | 21, 25 | AI | reviewers on Java 21+ can run it; developed on 25 | `pom.xml` |
| 18 | JUnit 5.13.4, compiler plugin 3.15.0, surefire 3.6.0 | checked with a dependency-security scanner | AI (engineer said proceed) | JUnit has no known vulnerabilities; its EPL-2.0 licence fails a "no copyleft" policy but it is test-only and never shipped | `pom.xml` |
| 19 | CLI has no `> ` prompt | prompt, no prompt | AI | piped output stays clean | `cli/Main` |

## Repo and process

| # | Decision | Options considered | Decided by | Why |
|---|---|---|---|---|
| 20 | Commit the `.md` docs to the repo | commit, keep local | Engineer | the brief needs them submitted together |
| 21 | No AI tool config files in the repo | — | Engineer | keep the repo to the deliverables |
| 22 | Published only when the engineer said so, on the engineer's personal account | — | Engineer | publishing is the engineer's call |
| 23 | Repo named `course-enrollment-waitlist`, not `pub-sub` | `pub-sub`, a name that says what it does | Engineer (AI's suggestion) | this isn't pub-sub: each freed seat goes to exactly one learner, not to every subscriber |

## Code-level choices

### Collections

| Holds | Chosen | Alternatives | Decided by | Why |
|---|---|---|---|---|
| Waitlist | `Queue<Long>` backed by **`ConcurrentLinkedQueue`** | `ArrayDeque` (v1, AI's pick): fast, rejects `null`. `LinkedList`: more memory, allows `null`. `LinkedBlockingQueue`: can be bounded. `PriorityQueue`: not FIFO | **Engineer, changed after v1** | thread-safe per call. The lock is still required, because enrolling reads capacity, the set and the queue together; the tests fail without it even with this queue |
| Waitlist duplicate check | `waitlist.contains(id)`, a linear scan | a separate `Set` index next to the queue | Engineer, confirmed after v1 | one collection to keep correct; fast enough at course size |
| Enrolled learners | `LinkedHashSet<Long>` | `HashSet`: random order. `TreeSet`: sorted by id. `ArrayList`: allows duplicates, slow `contains` | Engineer, confirmed after v1 | no duplicates, O(1) lookup, enroll order kept for `status` |
| Learner and offering stores | `ConcurrentHashMap` | `HashMap`: unsafe with concurrent updates. `Collections.synchronizedMap`: locks the whole map | Engineer, confirmed after v1 | learners are updated outside the offering lock |
| What callers get back | copies (`List.copyOf`) | unmodifiable live views | Engineer, confirmed after v1 | a frozen picture that can't change under the caller, or change the course |

### Learner model

| Topic | Chosen | Alternatives | Decided by | Why |
|---|---|---|---|---|
| Shape | **mutable class with setters**, Hibernate-style entity | immutable `record` (v1) | **Engineer, changed after v1** | update a learner in place, as with an entity |
| Thread safety | **`synchronized` getters and setters** | `volatile` fields; change only through a locked service method | Engineer | each read or write is atomic and visible across threads |
| Id and name | the `Learner` entity holds **`Long id` + `String name`** | a separate `LearnerRef` object; `String` id (v1); UUID | **Engineer, changed after v1** | one entity; the id is the key, the name is for display and can repeat |
| How ids are made | **generated 1, 2, 3…** by the store on first save | typed in by the user (v1) | **Engineer, changed after v1** | like a Hibernate generated id |
| Age | **`dateOfBirth`** stored; `getAge(today)` worked out, never stored | `int age` (v1) | **Engineer, changed after v1** | age stays correct over time, like a JPA `@Transient` getter |
| Equality | by id only, constant `hashCode` | by all fields | AI | name and subscription can change, so they can't define which learner it is |
| Bad learner data | **`LearnerService` returns `INVALID_LEARNER`**; the entity still refuses bad data as a last guard | throw an exception (v1) | **Engineer, changed after v1** | consistent with enroll and drop, which return results |

### Other code choices

| Topic | Chosen | Alternatives | Decided by | Why |
|---|---|---|---|---|
| Learner create/update | new **`LearnerService`** | methods on `EnrollmentService` | Engineer | keeps `EnrollmentService` about seats |
| Today's date | injected **`java.time.Clock`** | `LocalDate.now()` directly | Engineer | the 18th-birthday boundary can be tested exactly |
| Lock type | `ReentrantLock`, non-fair | fair lock; `synchronized`; `ReadWriteLock` | Engineer, confirmed after v1 | fastest; fairness only changes the order of truly simultaneous requests |
| Where the lock lives | `EnrollmentService` | inside `CourseOffering` | Engineer, confirmed after v1 | the whole check-then-act has to be covered |
| "Nobody promoted" | `promotedLearnerId` is `null` | `Optional<Long>` | Engineer, confirmed after v1 | matches `Queue.poll()`; documented on the record |
| Result shape | `record` + `Outcome` enum | a sealed type per outcome | Engineer, confirmed after v1 | one type to print and assert on |
| Concurrency tests | JUnit `@RepeatedTest(20)` + start latch | jcstress | Engineer, confirmed after v1 | no new dependency; it catches the races |
| CLI parsing | by hand | picocli | Engineer, confirmed after v1 | a handful of commands don't justify a dependency |
| Messages | name and id, e.g. `Ana Lopez (#1)` | id only | AI | names can repeat, so the id has to show |
| Offering id | stays text, `course-1` | numeric like learners | AI | there is only one offering |
| Rename / change date of birth | not added | setter commands in the CLI | AI | nothing in the brief needs it |

## Clarifying questions

### Asked before building

| Question | Answer |
|---|---|
| Which language? | Java + Maven |
| What happens to an ineligible learner at the front of the waitlist? | skipped and removed |
| Service with CLI, HTTP API, or tests only? | service + small CLI |
| Does it need to be thread-safe? | yes, one lock + concurrency test |
| Subscription *and* age, or *either*? | both (AND) |
| Is exactly 18 eligible? | yes (`>= 18`) |
| One class, or layered? | layered |
| Commit the docs to the repo? | yes |
| Repo name, visibility, account? | `course-enrollment-waitlist`, public, the engineer's personal account |

### Asked after the first version was built

The first version (v1) answered these on its own, from the approved design or as AI calls. The engineer was then
asked each one directly; the answers are recorded in the tables above.

- **Behaviour:** do lapsed enrolled learners keep their seat (yes) · can a waitlisted learner drop (yes) ·
  what does a repeat drop return (`NOT_ENROLLED`) · where does a removed learner rejoin (back of the queue) ·
  can ineligible learners wait (no) · enrolled-and-ineligible re-request (**`PREREQUISITE_NOT_MET`**, changed) ·
  how do ids relate to names (**add a name field**, changed) · can capacity change (no) · survive restarts (no) ·
  throw or return (return).
- **Code:** waitlist collection (**`ConcurrentLinkedQueue`**, changed) · duplicate check (scan) · enrolled
  collection (`LinkedHashSet`) · stores (`ConcurrentHashMap`) · lock type (non-fair `ReentrantLock`) · lock
  location (service) · "nobody promoted" (`null`) · result shape (record + enum) · learner shape (**mutable
  class**, changed) · age (**date of birth + derived age**, changed) · id object (**`Learner` holds `Long id` +
  name**, changed) · id generation (**1, 2, 3…**, changed) · mutable safety (`synchronized`) · bad learner data
  (**return a result**, changed) · race tests (`@RepeatedTest`) · learner API (**`LearnerService`**) · today's
  date (**`Clock`**) · CLI parsing (by hand) · copies vs views (copies).

### Still open

Out of scope for this slice, but a real registration system would have to answer them:

- Is there a maximum waitlist size?
- Should a promoted learner be told, and get time to accept before the seat goes to the next person?
- Should a learner removed from the waitlist be told why?
- Is there an enrollment deadline, after which promotion stops?
- Is there any priority beyond FIFO (for example required-course learners first)?
- Who may enroll or drop someone else: admins only, or the learner themselves?
- Is an audit history of enrollments, drops and promotions needed?
- Should a learner be able to correct their name or date of birth?
