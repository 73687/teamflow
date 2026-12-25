package pl.vistula.teamflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Every test goes through the whole application: HTTP, security, services, SQL and a real PostgreSQL. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(EmbeddedDatabaseConfig.class)
class ApiIntegrationTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    JdbcClient jdbc;

    /** A registered person: their token, id and email. */
    record Person(String token, int id, String email) {
    }

    Person anna;
    int project;

    @BeforeEach
    void createOwnerAndProject() throws Exception {
        anna = register("Anna");
        project = read(call(anna, "POST", "/api/projects", "{\"name\":\"Test\"}")
                .andExpect(status().isCreated()), "$.id");
    }

    // ---- authentication ----

    @Test
    void apiNeedsToken() throws Exception {
        mvc.perform(get("/api/projects")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/projects").header("Authorization", "Bearer " + anna.token() + "x"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void loginChecksPassword() throws Exception {
        call(null, "POST", "/api/auth/login", "{\"email\":\"%s\",\"password\":\"password123\"}"
                .formatted(anna.email().toUpperCase())).andExpect(status().isOk());
        call(null, "POST", "/api/auth/login", "{\"email\":\"%s\",\"password\":\"wrong\"}".formatted(anna.email()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Wrong email or password"));
    }

    @Test
    void registrationReportsInvalidFieldsAndDuplicates() throws Exception {
        call(null, "POST", "/api/auth/register", "{\"email\":\"nope\",\"displayName\":\"\",\"password\":\"1\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.displayName").exists())
                .andExpect(jsonPath("$.errors.password").exists());
        call(null, "POST", "/api/auth/register",
                "{\"email\":\"%s\",\"displayName\":\"X\",\"password\":\"password123\"}".formatted(anna.email()))
                .andExpect(status().isConflict());
        // 40 Cyrillic letters are 80 bytes, more than BCrypt can read
        call(null, "POST", "/api/auth/register",
                "{\"email\":\"long@test.pl\",\"displayName\":\"X\",\"password\":\"%s\"}".formatted("я".repeat(40)))
                .andExpect(status().isBadRequest());
    }

    // ---- access rules ----

    @Test
    void outsiderCannotSeeProjectOrTask() throws Exception {
        int task = createTask("Secret");
        Person stranger = register("Stranger");
        call(stranger, "GET", "/api/projects/" + project, null).andExpect(status().isNotFound());
        call(stranger, "GET", "/api/projects/" + project + "/tasks", null).andExpect(status().isNotFound());
        call(stranger, "GET", "/api/projects/" + project + "/stats", null).andExpect(status().isNotFound());
        call(stranger, "GET", "/api/tasks/" + task, null).andExpect(status().isNotFound());
        call(stranger, "DELETE", "/api/tasks/" + task, null).andExpect(status().isNotFound());
        call(stranger, "GET", "/api/projects", null).andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void rolesLimitActions() throws Exception {
        Person viewer = register("Viewer");
        Person member = register("Member");
        addMember(viewer, "VIEWER");
        addMember(member, "MEMBER");
        String tasks = "/api/projects/" + project + "/tasks";

        call(viewer, "GET", tasks, null).andExpect(status().isOk());
        call(viewer, "POST", tasks, taskJson("X", null, null)).andExpect(status().isForbidden());
        call(member, "POST", tasks, taskJson("X", null, null)).andExpect(status().isCreated());
        call(member, "DELETE", "/api/projects/" + project, null).andExpect(status().isForbidden());
        call(anna, "DELETE", "/api/projects/" + project, null).andExpect(status().isNoContent());
    }

    @Test
    void lastOwnerCannotLeave() throws Exception {
        String me = "/api/projects/" + project + "/members/" + anna.id();
        call(anna, "DELETE", me, null).andExpect(status().isConflict());
        call(anna, "PUT", me, "{\"role\":\"VIEWER\"}").andExpect(status().isConflict());
    }

    @Test
    void removedMemberLosesTasks() throws Exception {
        Person member = register("Member");
        addMember(member, "MEMBER");
        int task = createTask("Mine", member.id());
        call(anna, "DELETE", "/api/projects/" + project + "/members/" + member.id(), null)
                .andExpect(status().isNoContent());
        call(anna, "GET", "/api/tasks/" + task, null).andExpect(jsonPath("$.task.assigneeId").isEmpty());
        call(member, "GET", "/api/tasks/" + task, null).andExpect(status().isNotFound());
    }

    // ---- tasks ----

    @Test
    void createReadUpdateDelete() throws Exception {
        int task = createTask("First");
        call(anna, "PUT", "/api/tasks/" + task, taskJson("Renamed", null, 0))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.task.title").value("Renamed"))
                .andExpect(jsonPath("$.task.version").value(1));
        call(anna, "DELETE", "/api/tasks/" + task, null).andExpect(status().isNoContent());
        call(anna, "GET", "/api/tasks/" + task, null).andExpect(status().isNotFound());
    }

    @Test
    void staleUpdateIsRejected() throws Exception {
        int task = createTask("Shared");
        call(anna, "PUT", "/api/tasks/" + task, taskJson("Mine", null, 0)).andExpect(status().isOk());
        call(anna, "PUT", "/api/tasks/" + task, taskJson("Late", null, 0)).andExpect(status().isConflict());
        call(anna, "GET", "/api/tasks/" + task, null).andExpect(jsonPath("$.task.title").value("Mine"));
    }

    @Test
    void invalidInputGivesReadableErrors() throws Exception {
        String url = "/api/projects/" + project + "/tasks";
        call(anna, "POST", url, "{\"title\":\" \",\"priority\":\"LOW\",\"estimateHours\":0}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.title").exists())
                .andExpect(jsonPath("$.errors.estimateHours").exists());
        call(anna, "POST", url, "{broken").andExpect(status().isBadRequest());
        call(anna, "GET", url + "?status=WRONG", null).andExpect(status().isBadRequest());
        call(anna, "GET", url + "?size=5000", null).andExpect(status().isBadRequest());
        call(anna, "POST", url, taskJson("X", register("Outsider").id(), null)).andExpect(status().isBadRequest());
    }

    @Test
    void filtersAndPages() throws Exception {
        createTask("Buy 100% cotton");
        createTask("Paint walls", anna.id());
        createTask("Paint door");
        String url = "/api/projects/" + project + "/tasks";
        call(anna, "GET", url + "?q=PAINT", null).andExpect(jsonPath("$.total").value(2));
        call(anna, "GET", url + "?q=100%25 c", null).andExpect(jsonPath("$.total").value(1));
        call(anna, "GET", url + "?q=paint&assigneeId=" + anna.id(), null)
                .andExpect(jsonPath("$.items[*].title", hasItem("Paint walls")))
                .andExpect(jsonPath("$.total").value(1));
        call(anna, "GET", url + "?page=1&size=2", null)
                .andExpect(jsonPath("$.items", hasSize(1))).andExpect(jsonPath("$.total").value(3));
        call(anna, "GET", url + "?overdue=true", null).andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void onlyAuthorDeletesComment() throws Exception {
        int task = createTask("Discuss");
        Person member = register("Member");
        addMember(member, "MEMBER");
        int comment = read(call(anna, "POST", "/api/tasks/" + task + "/comments", "{\"body\":\"<b>Hi</b>\"}")
                .andExpect(status().isCreated()), "$[0].id");
        String url = "/api/tasks/" + task + "/comments/" + comment;
        call(member, "DELETE", url, null).andExpect(status().isNotFound());
        call(anna, "DELETE", url, null).andExpect(status().isNoContent());
    }

    // ---- dependencies ----

    @Test
    void blockedTaskCannotStart() throws Exception {
        int first = createTask("Foundation");
        int second = createTask("Roof");
        depend(second, first).andExpect(status().isOk())
                .andExpect(jsonPath("$.task.openBlockers").value(1));

        move(second, "IN_PROGRESS", 0).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Finish \"Foundation\" first"));
        move(first, "DONE", 0).andExpect(status().isOk());
        move(second, "IN_PROGRESS", 0).andExpect(status().isOk());
        // the roof has started, so the foundation cannot be reopened
        move(first, "TODO", 1).andExpect(status().isConflict());
    }

    @Test
    void cyclesAreRejected() throws Exception {
        int a = createTask("A");
        int b = createTask("B");
        int c = createTask("C");
        depend(b, a).andExpect(status().isOk());
        depend(c, b).andExpect(status().isOk());
        depend(a, c).andExpect(status().isConflict()).andExpect(jsonPath("$.detail", containsString("circle")));
        depend(a, a).andExpect(status().isConflict());
    }

    @Test
    void dependencyStaysInsideOneProject() throws Exception {
        int here = createTask("Here");
        int other = read(call(anna, "POST", "/api/projects", "{\"name\":\"Other\"}"), "$.id");
        int there = read(call(anna, "POST", "/api/projects/" + other + "/tasks", taskJson("There", null, null)),
                "$.task.id");
        depend(here, there).andExpect(status().isNotFound());
    }

    /** Two opposite dependencies sent at the same moment: the lock must let only one of them in. */
    @Test
    void simultaneousRequestsCannotCreateCycle() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int round = 0; round < 10; round++) {
                int a = createTask("A" + round);
                int b = createTask("B" + round);
                CyclicBarrier barrier = new CyclicBarrier(2);
                Callable<Integer> one = () -> statusAfter(barrier, a, b);
                Callable<Integer> two = () -> statusAfter(barrier, b, a);
                List<Future<Integer>> results = pool.invokeAll(List.of(one, two));
                assertThat(List.of(results.get(0).get(), results.get(1).get())).containsExactlyInAnyOrder(200, 409);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    private int statusAfter(CyclicBarrier barrier, int task, int blocker) throws Exception {
        barrier.await();
        return depend(task, blocker).andReturn().getResponse().getStatus();
    }

    // ---- analytics ----

    @Test
    void statsAndPlan() throws Exception {
        int a = createTask("A", anna.id());
        int b = createTask("B");
        createTask("C");
        depend(b, a);
        move(a, "DONE", 0);
        String url = "/api/projects/" + project;
        call(anna, "GET", url + "/stats", null)
                .andExpect(jsonPath("$.summary.total").value(3))
                .andExpect(jsonPath("$.summary.done").value(1))
                .andExpect(jsonPath("$.summary.remainingHours").value(8))
                .andExpect(jsonPath("$.workload", hasSize(1)))
                .andExpect(jsonPath("$.workload[0].name").value("Unassigned"))
                .andExpect(jsonPath("$.workload[0].sharePercent").value(100.0))
                .andExpect(jsonPath("$.weeks", hasSize(8)))
                .andExpect(jsonPath("$.weeks[7].created").value(3))
                .andExpect(jsonPath("$.weeks[7].completed").value(1))
                .andExpect(jsonPath("$.weeks[7].openAtEnd").value(2))
                .andExpect(jsonPath("$.weeks[6].openAtEnd").value(0));
        call(anna, "GET", url + "/plan", null)
                .andExpect(jsonPath("$.totalHours").value(4))
                .andExpect(jsonPath("$.rows", hasSize(2)));
        call(anna, "GET", url + "/activity", null)
                .andExpect(jsonPath("$[0].message").value("moved \"A\" to done"));
    }

    // ---- demo, documentation, website ----

    @Test
    void demoAccountIsReadyToUseAndExpires() throws Exception {
        ResultActions demo = call(null, "POST", "/api/auth/demo", null).andExpect(status().isCreated());
        Person guest = new Person(read(demo, "$.token"), read(demo, "$.user.id"), null);
        int demoProject = read(call(guest, "GET", "/api/projects", null), "$[0].id");
        call(guest, "GET", "/api/projects/" + demoProject + "/plan", null)
                .andExpect(jsonPath("$.totalHours").value(50));

        jdbc.sql("UPDATE users SET created_at = now() - interval '60 days' WHERE id = :id")
                .param("id", guest.id()).update();
        call(null, "POST", "/api/auth/demo", null).andExpect(status().isCreated());
        call(guest, "GET", "/api/auth/me", null).andExpect(status().isUnauthorized());
    }

    @Test
    void publicPagesWork() throws Exception {
        mvc.perform(get("/index.html")).andExpect(status().isOk()).andExpect(content().string(containsString("TeamFlow")));
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/tasks/{id}/status'].patch").exists());
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
        mvc.perform(get("/no-such-page")).andExpect(status().isNotFound());
    }

    // ---- helpers ----

    private Person register(String name) throws Exception {
        String email = UUID.randomUUID() + "@test.pl";
        ResultActions result = call(null, "POST", "/api/auth/register",
                "{\"email\":\"%s\",\"displayName\":\"%s\",\"password\":\"password123\"}".formatted(email, name))
                .andExpect(status().isCreated());
        return new Person(read(result, "$.token"), read(result, "$.user.id"), email);
    }

    private void addMember(Person person, String role) throws Exception {
        call(anna, "POST", "/api/projects/" + project + "/members",
                "{\"email\":\"%s\",\"role\":\"%s\"}".formatted(person.email(), role)).andExpect(status().isCreated());
    }

    private int createTask(String title) throws Exception {
        return createTask(title, null);
    }

    private int createTask(String title, Integer assignee) throws Exception {
        return read(call(anna, "POST", "/api/projects/" + project + "/tasks", taskJson(title, assignee, null))
                .andExpect(status().isCreated()), "$.task.id");
    }

    private static String taskJson(String title, Integer assignee, Integer version) {
        return "{\"title\":\"%s\",\"priority\":\"MEDIUM\",\"estimateHours\":4,\"assigneeId\":%s,\"version\":%s}"
                .formatted(title, assignee, version);
    }

    private ResultActions depend(int task, int blocker) throws Exception {
        return call(anna, "PUT", "/api/tasks/" + task + "/dependencies/" + blocker, null);
    }

    private ResultActions move(int task, String status, int version) throws Exception {
        return call(anna, "PATCH", "/api/tasks/" + task + "/status",
                "{\"status\":\"%s\",\"version\":%d}".formatted(status, version));
    }

    private ResultActions call(Person person, String method, String url, String json) throws Exception {
        var builder = request(HttpMethod.valueOf(method), java.net.URI.create(url.replace(" ", "%20")));
        if (person != null) {
            builder.header("Authorization", "Bearer " + person.token());
        }
        if (json != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(json);
        }
        return mvc.perform(builder);
    }

    private static <T> T read(ResultActions result, String path) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), path);
    }
}
