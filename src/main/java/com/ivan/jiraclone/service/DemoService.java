package com.ivan.jiraclone.service;

import com.ivan.jiraclone.Repository.CommentRepository;
import com.ivan.jiraclone.Repository.IssueRepository;
import com.ivan.jiraclone.Repository.NotificationRepository;
import com.ivan.jiraclone.Repository.PasswordResetTokenRepository;
import com.ivan.jiraclone.Repository.ProjectRepository;
import com.ivan.jiraclone.Repository.UserRepository;
import com.ivan.jiraclone.Repository.WorkspaceRepository;
import com.ivan.jiraclone.enums.Priority;
import com.ivan.jiraclone.enums.Status;
import com.ivan.jiraclone.enums.SubscriptionStatus;
import com.ivan.jiraclone.model.Comment;
import com.ivan.jiraclone.model.Issue;
import com.ivan.jiraclone.model.Notification;
import com.ivan.jiraclone.model.Project;
import com.ivan.jiraclone.model.User;
import com.ivan.jiraclone.model.Workspace;
import com.ivan.jiraclone.security.JwtUtil;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The demo that opens in one click. All visitors share one ordinary DEVELOPER account.
 * It has no password that anybody knows: /api/auth/demo is the only way in.
 * UserService and PasswordResetService refuse every change to the account itself.
 */
@Service
public class DemoService {

    private static final LocalTime RESET_AT = LocalTime.of(3, 0);
    /** .invalid can never be a real address, so nobody receives an email for these accounts. */
    private static final String EMAIL_DOMAIN = "@jiraclone.invalid";

    private final UserRepository userRepository;
    private final WorkspaceRepository workspaceRepository;
    private final ProjectRepository projectRepository;
    private final IssueRepository issueRepository;
    private final CommentRepository commentRepository;
    private final NotificationRepository notificationRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final DeletionService deletionService;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final TransactionTemplate transaction;

    public DemoService(UserRepository userRepository, WorkspaceRepository workspaceRepository, ProjectRepository projectRepository,
                       IssueRepository issueRepository, CommentRepository commentRepository,
                       NotificationRepository notificationRepository, PasswordResetTokenRepository passwordResetTokenRepository,
                       DeletionService deletionService, PasswordEncoder passwordEncoder, JwtUtil jwtUtil, TransactionTemplate transaction) {
        this.userRepository = userRepository;
        this.workspaceRepository = workspaceRepository;
        this.projectRepository = projectRepository;
        this.issueRepository = issueRepository;
        this.commentRepository = commentRepository;
        this.notificationRepository = notificationRepository;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.deletionService = deletionService;
        this.passwordEncoder = passwordEncoder;
        this.jwtUtil = jwtUtil;
        this.transaction = transaction;
    }

    /** A login token for the demo account. Fills the demo first if it is empty, or if the server slept through the night. */
    public synchronized String logIn() {
        if (needsReset()) {
            reset();
        }
        User demo = userRepository.findByEmail("demo" + EMAIL_DOMAIN).orElseThrow();
        return jwtUtil.generateToken(demo.getUsername(), demo.getId(), demo.getRole());
    }

    /** Deletes everything visitors made and fills the demo again, all or nothing. The accounts keep their ids, so open logins stay. */
    @Scheduled(cron = "0 0 3 * * *") // RESET_AT
    public synchronized void reset() {
        transaction.executeWithoutResult(status -> {
            List<Long> people = List.of(account("demo").getId(), account("ana.petrovic").getId(), account("marko.ilic").getId());
            people.forEach(this::deleteWorkOf);
            fill(people.stream().map(id -> userRepository.findById(id).orElseThrow()).toList());
        });
    }

    private boolean needsReset() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime today = now.toLocalDate().atTime(RESET_AT);
        LocalDateTime lastReset = today.isAfter(now) ? today.minusDays(1) : today;
        return workspaceRepository.findByDemoTrue().stream()
                .noneMatch(w -> !w.getCreatedAt().isBefore(lastReset) && !issueRepository.findByWorkspaceId(w.getId()).isEmpty());
    }

    /** Found by email, because someone real may already have the username. */
    private User account(String name) {
        User user = userRepository.findByEmail(name + EMAIL_DOMAIN).orElseGet(User::new);
        if (user.getId() == null) {
            user.setEmail(name + EMAIL_DOMAIN);
            user.setUsername(freeUsername(name));
            user.setPassword(passwordEncoder.encode(UUID.randomUUID().toString())); // nobody knows it
        }
        user.setRole("DEVELOPER");
        user.setDemo(true);
        user.setSubscriptionStatus(SubscriptionStatus.FREE);
        return userRepository.saveAndFlush(user);
    }

    private String freeUsername(String name) {
        String username = name;
        for (int i = 2; userRepository.findByUsername(username).isPresent(); i++) {
            username = name + i;
        }
        return username;
    }

    private void deleteWorkOf(Long userId) {
        workspaceRepository.findByOwnerId(userId).forEach(workspace -> deletionService.deleteWorkspace(workspace.getId()));
        workspaceRepository.removeFromAllWorkspaces(userId); // someone real can have added the demo account
        notificationRepository.deleteByRecipient(userId);
        passwordResetTokenRepository.deleteByOwner(userId);
    }

    // --- The example project ---

    private void fill(List<User> people) {
        User demo = people.get(0), ana = people.get(1), marko = people.get(2);

        Workspace workspace = new Workspace();
        workspace.setName("Corner Bakery");
        workspace.setDescription("Three people building the online shop of a small bakery");
        workspace.setCreatedAt(LocalDateTime.now());
        workspace.setOwner(demo);
        workspace.setMembers(Set.of(ana, marko));
        workspace.setDemo(true);
        workspaceRepository.save(workspace);

        Project project = new Project();
        project.setName("Online orders");
        project.setDescription("Customers order bread on their phone and pick it up at the shop");
        project.setWorkspace(workspace);
        projectRepository.save(project);

        Issue sketch = issue(project, 1, "Sketch the order page", "Phone first. Most customers order on the bus in the morning.", Status.DONE, Priority.MEDIUM, ana, ana);
        issue(project, 2, "Set up the shop database", "Products, orders, customers and opening hours.", Status.DONE, Priority.HIGH, marko, marko);
        issue(project, 3, "Photograph the 20 best sellers", "Same light and same background for all of them.", Status.DONE, Priority.LOW, ana, demo);
        Issue slots = issue(project, 1, "Let customers choose a pickup time", "Slots of 15 minutes during opening hours, with at most 8 orders each.", Status.IN_REVIEW, Priority.HIGH, demo, marko);
        issue(project, 2, "Send an email when an order is ready", "Order number, pickup time and address. Nothing else.", Status.IN_REVIEW, Priority.MEDIUM, marko, ana);
        Issue cart = issue(project, 1, "Cart forgets everything after a reload", "Add two items and reload the page. The cart is empty. It happens on every phone we tried.", Status.IN_PROGRESS, Priority.CRITICAL, ana, demo);
        issue(project, 2, "Show allergens on every product", "Gluten, nuts, milk and eggs. Required by law before we open.", Status.IN_PROGRESS, Priority.HIGH, demo, ana);
        issue(project, 3, "Card payments at checkout", "Test with a declined card too.", Status.IN_PROGRESS, Priority.HIGH, marko, marko);
        Issue soldOut = issue(project, 1, "Mark products as sold out", "The staff need one button per product. It turns itself off the next morning.", Status.TO_DO, Priority.HIGH, ana, demo);
        issue(project, 2, "Reorder last week's order in one tap", "Regulars buy the same bread every week.", Status.TO_DO, Priority.MEDIUM, demo, marko);
        issue(project, 3, "Print orders in the kitchen", "The bakers do not want to look at a screen with flour on their hands.", Status.TO_DO, Priority.MEDIUM, marko, null);
        issue(project, 4, "Add a page with opening hours and a map", null, Status.TO_DO, Priority.LOW, ana, null);

        comment(sketch, ana, 9 * 24, "Three sketches are in the shared folder. I like the second one most.");
        comment(sketch, demo, 8 * 24, "The second one. The big photo makes me hungry.");
        comment(cart, ana, 50, "Found it while testing on my own phone. I lost my cart twice.");
        comment(cart, marko, 47, "We only keep the cart in memory. Saving it in the browser should be enough for now.");
        comment(cart, demo, 26, "I am on it. I will also keep it when someone logs in halfway.");
        comment(slots, marko, 22, "Ready for review. A full slot is shown in grey and cannot be chosen.");
        comment(slots, demo, 5, "Works well. Can we hide the slots that have already passed today?");
        comment(soldOut, ana, 3, "The staff asked for this again this morning.");

        notification(demo, cart, 49, true);
        notification(demo, soldOut, 2, false);
    }

    private Issue issue(Project project, int place, String title, String description, Status status, Priority priority, User reporter, User assignee) {
        Issue issue = new Issue();
        issue.setProject(project);
        issue.setPosition(place * 1000.0);
        issue.setTitle(title);
        issue.setDescription(description);
        issue.setStatus(status);
        issue.setPriority(priority);
        issue.setReporter(reporter);
        issue.setAssignee(assignee);
        return issueRepository.save(issue);
    }

    private void comment(Issue issue, User author, int hoursAgo, String text) {
        Comment comment = new Comment();
        comment.setIssue(issue);
        comment.setAuthor(author);
        comment.setCreatedAt(LocalDateTime.now().minusHours(hoursAgo));
        comment.setContent(text);
        commentRepository.save(comment);
    }

    private void notification(User user, Issue issue, int hoursAgo, boolean read) {
        Notification notification = new Notification();
        notification.setUser(user);
        notification.setIssue(issue);
        notification.setMessage("You have been assigned to: " + issue.getTitle());
        notification.setCreatedAt(LocalDateTime.now().minusHours(hoursAgo));
        notification.setRead(read);
        notificationRepository.save(notification);
    }
}
