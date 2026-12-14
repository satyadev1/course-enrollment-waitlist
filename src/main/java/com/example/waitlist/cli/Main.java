package com.example.waitlist.cli;

import com.example.waitlist.domain.CourseOffering;
import com.example.waitlist.domain.Learner;
import com.example.waitlist.repository.InMemoryLearnerRepository;
import com.example.waitlist.repository.InMemoryOfferingRepository;
import com.example.waitlist.repository.LearnerRepository;
import com.example.waitlist.service.EnrollmentService;
import com.example.waitlist.service.LearnerService;
import com.example.waitlist.service.OfferingSnapshot;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.List;

import static java.nio.charset.StandardCharsets.UTF_8;

/** Reads one command per line from stdin and prints what happened. */
public final class Main {

    private static final String HELP = """
            commands:
              learner <name...> <yyyy-mm-dd> <yes|no>   register a learner (date of birth, has subscription); gets the next id
              subscription <id> <yes|no>               change a learner's subscription
              enroll <id>
              drop <id>
              status
              help
              quit""";

    private Main() {
    }

    public static void main(String[] args) throws IOException {
        int capacity;
        try {
            capacity = args.length > 0 ? Integer.parseInt(args[0]) : 2;
            if (capacity < 1) {
                throw new NumberFormatException(args[0]);
            }
        } catch (NumberFormatException e) {
            System.err.println("error: capacity must be a whole number of at least 1: " + args[0]);
            System.exit(2);
            return;
        }
        run(new BufferedReader(new InputStreamReader(System.in, UTF_8)), System.out, capacity, Clock.systemDefaultZone());
    }

    static void run(BufferedReader in, PrintStream out, int capacity, Clock clock) throws IOException {
        InMemoryLearnerRepository learners = new InMemoryLearnerRepository();
        InMemoryOfferingRepository offerings = new InMemoryOfferingRepository();
        offerings.save(new CourseOffering("course-1", "Course 1", capacity));
        LearnerService learnerService = new LearnerService(learners, clock);
        EnrollmentService enrollment = new EnrollmentService(offerings, learners, "course-1", clock);
        out.println("course-1, capacity " + capacity + ". Type 'help' for commands.");

        String line;
        while ((line = in.readLine()) != null) {
            String[] p = line.trim().split("\\s+");
            switch (p[0]) {
                case "" -> { }
                case "learner" -> register(p, learnerService, out);
                case "subscription" -> {
                    Long id = p.length == 3 && isYesNo(p[2]) ? parseId(p[1], out) : usage(out, "subscription <id> <yes|no>");
                    if (id != null) {
                        var r = learnerService.setSubscription(id, p[2].equals("yes"));
                        out.println(r.outcome() + ": " + r.message());
                    }
                }
                case "enroll", "drop" -> {
                    Long id = p.length == 2 ? parseId(p[1], out) : usage(out, p[0] + " <id>");
                    if (id != null) {
                        var r = p[0].equals("enroll") ? enrollment.enroll(id) : enrollment.drop(id);
                        out.println(r.outcome() + ": " + r.message());
                    }
                }
                case "status" -> {
                    OfferingSnapshot s = enrollment.status();
                    out.println("capacity " + s.capacity() + " | enrolled " + labels(s.enrolled(), learners)
                            + " | waitlist " + labels(s.waitlist(), learners));
                }
                case "help" -> out.println(HELP);
                case "quit", "exit" -> {
                    return;
                }
                default -> out.println("usage: unknown command '" + p[0] + "', type 'help'");
            }
        }
    }

    // learner <name...> <yyyy-mm-dd> <yes|no>: the name is everything between the command and the date
    private static void register(String[] p, LearnerService learnerService, PrintStream out) {
        if (p.length < 4 || !isYesNo(p[p.length - 1])) {
            usage(out, "learner <name...> <yyyy-mm-dd> <yes|no>");
            return;
        }
        String name = String.join(" ", Arrays.copyOfRange(p, 1, p.length - 2));
        LocalDate dateOfBirth;
        try {
            dateOfBirth = LocalDate.parse(p[p.length - 2]);
        } catch (DateTimeParseException e) {
            out.println("error: date of birth must be yyyy-mm-dd: " + p[p.length - 2]);
            return;
        }
        var r = learnerService.register(name, dateOfBirth, p[p.length - 1].equals("yes"));
        out.println(r.outcome() + ": " + r.message());
    }

    private static Long parseId(String text, PrintStream out) {
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException e) {
            out.println("error: learner id must be a number: " + text);
            return null;
        }
    }

    private static Long usage(PrintStream out, String syntax) {
        out.println("usage: " + syntax);
        return null;
    }

    private static boolean isYesNo(String s) {
        return s.equals("yes") || s.equals("no");
    }

    private static List<String> labels(List<Long> ids, LearnerRepository learners) {
        return ids.stream().map(id -> learners.findById(id).map(Learner::toString).orElse("#" + id)).toList();
    }
}
