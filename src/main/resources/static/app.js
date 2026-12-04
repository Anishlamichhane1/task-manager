// Task Manager frontend: plain JavaScript, no framework.
// It talks to the Spring Boot API with fetch() and keeps the JWT in localStorage.

const TOKEN_KEY = "tm_token";
const NAME_KEY = "tm_name";

let authMode = "login"; // or "register"

// ---------- API helper ----------

// Wraps fetch(): adds the JSON header and the Bearer token, and turns error
// responses into thrown Errors with a readable message.
async function api(path, options = {}) {
    const headers = { "Content-Type": "application/json" };
    const token = localStorage.getItem(TOKEN_KEY);
    if (token) headers["Authorization"] = `Bearer ${token}`;

    const res = await fetch(path, { ...options, headers });

    if (res.status === 401 && token) {
        // token expired or invalid: send the user back to the login screen
        logout();
        throw new Error("Your session expired. Please log in again.");
    }
    if (res.status === 204) return null;

    const body = await res.json().catch(() => null);
    if (!res.ok) {
        const fieldErrors = body && body.errors
            ? Object.entries(body.errors).map(([f, m]) => `${f} ${m}`).join(", ")
            : "";
        throw new Error(fieldErrors || (body && body.detail) || `Request failed (${res.status})`);
    }
    return body;
}

// ---------- Auth ----------

const authView = document.getElementById("auth-view");
const tasksView = document.getElementById("tasks-view");
const authForm = document.getElementById("auth-form");
const authError = document.getElementById("auth-error");

document.querySelectorAll(".tab").forEach(tab => {
    tab.addEventListener("click", () => {
        authMode = tab.dataset.mode;
        document.querySelectorAll(".tab").forEach(t => t.classList.toggle("active", t === tab));
        document.getElementById("name-field").classList.toggle("hidden", authMode === "login");
        authForm.name.required = authMode === "register";
        document.getElementById("auth-submit").textContent = authMode === "login" ? "Log in" : "Create account";
        authError.textContent = "";
    });
});

authForm.addEventListener("submit", async (e) => {
    e.preventDefault();
    authError.textContent = "";
    const data = {
        email: authForm.email.value,
        password: authForm.password.value,
    };
    if (authMode === "register") data.name = authForm.name.value;

    try {
        const res = await api(`/api/auth/${authMode}`, { method: "POST", body: JSON.stringify(data) });
        localStorage.setItem(TOKEN_KEY, res.token);
        localStorage.setItem(NAME_KEY, res.name);
        authForm.reset();
        showTasks();
    } catch (err) {
        authError.textContent = err.message;
    }
});

document.getElementById("logout-btn").addEventListener("click", logout);

function logout() {
    localStorage.removeItem(TOKEN_KEY);
    localStorage.removeItem(NAME_KEY);
    tasksView.classList.add("hidden");
    document.getElementById("user-area").classList.add("hidden");
    authView.classList.remove("hidden");
}

function showTasks() {
    authView.classList.add("hidden");
    tasksView.classList.remove("hidden");
    document.getElementById("user-area").classList.remove("hidden");
    document.getElementById("user-name").textContent = localStorage.getItem(NAME_KEY) || "";
    refresh();
}

// ---------- Tasks ----------

const taskForm = document.getElementById("task-form");
const taskError = document.getElementById("task-error");
const taskList = document.getElementById("task-list");
const filterSelect = document.getElementById("filter");
const sortSelect = document.getElementById("sort");

filterSelect.addEventListener("change", loadTasks);
sortSelect.addEventListener("change", loadTasks);
document.getElementById("cancel-edit").addEventListener("click", resetTaskForm);

async function refresh() {
    await Promise.all([loadTasks(), loadSummary()]);
}

async function loadSummary() {
    try {
        const s = await api("/api/tasks/summary");
        document.getElementById("stat-todo").textContent = s.todo;
        document.getElementById("stat-progress").textContent = s.inProgress;
        document.getElementById("stat-done").textContent = s.done;
        document.getElementById("stat-overdue").textContent = s.overdue;
    } catch (err) {
        console.error(err);
    }
}

async function loadTasks() {
    const params = new URLSearchParams({ filter: filterSelect.value });
    if (sortSelect.value) params.set("sort", sortSelect.value);
    try {
        const tasks = await api(`/api/tasks?${params}`);
        renderTasks(tasks);
    } catch (err) {
        taskError.textContent = err.message;
    }
}

// Builds the list with DOM methods and textContent (never innerHTML with user
// data), so a task titled "<script>..." is shown as text instead of run.
function renderTasks(tasks) {
    taskList.replaceChildren();
    document.getElementById("empty-msg").classList.toggle("hidden", tasks.length > 0);

    for (const task of tasks) {
        const li = document.createElement("li");
        li.className = `task priority-${task.priority}` + (task.status === "DONE" ? " done" : "");

        const checkbox = document.createElement("input");
        checkbox.type = "checkbox";
        checkbox.checked = task.status === "DONE";
        checkbox.title = "Mark done";
        checkbox.addEventListener("change", () => toggleDone(task, checkbox.checked));

        const body = document.createElement("div");
        body.className = "task-body";

        const title = document.createElement("div");
        title.className = "task-title";
        title.textContent = task.title;
        body.appendChild(title);

        if (task.description) {
            const desc = document.createElement("div");
            desc.className = "task-desc";
            desc.textContent = task.description;
            body.appendChild(desc);
        }

        const meta = document.createElement("div");
        meta.className = "task-meta";
        meta.appendChild(span(task.dueDate ? `Due ${formatDate(task.dueDate)}` : "No deadline"));
        meta.appendChild(span(`${capitalize(task.priority)} priority`));
        meta.appendChild(span(task.status.replace("_", " ").toLowerCase()));
        if (task.overdue) meta.appendChild(span("Overdue", "badge-overdue"));
        body.appendChild(meta);

        const editBtn = document.createElement("button");
        editBtn.className = "small";
        editBtn.textContent = "Edit";
        editBtn.addEventListener("click", () => startEdit(task));

        const delBtn = document.createElement("button");
        delBtn.className = "danger";
        delBtn.textContent = "Delete";
        delBtn.addEventListener("click", () => deleteTask(task.id));

        li.append(checkbox, body, editBtn, delBtn);
        taskList.appendChild(li);
    }
}

taskForm.addEventListener("submit", async (e) => {
    e.preventDefault();
    taskError.textContent = "";
    const id = taskForm.id.value;
    const data = {
        title: taskForm.title.value,
        description: taskForm.description.value || null,
        dueDate: taskForm.dueDate.value || null,
        priority: taskForm.priority.value,
        status: taskForm.status.value,
    };
    try {
        if (id) {
            await api(`/api/tasks/${id}`, { method: "PUT", body: JSON.stringify(data) });
        } else {
            await api("/api/tasks", { method: "POST", body: JSON.stringify(data) });
        }
        resetTaskForm();
        refresh();
    } catch (err) {
        taskError.textContent = err.message;
    }
});

function startEdit(task) {
    taskForm.id.value = task.id;
    taskForm.title.value = task.title;
    taskForm.description.value = task.description || "";
    taskForm.dueDate.value = task.dueDate || "";
    taskForm.priority.value = task.priority;
    taskForm.status.value = task.status;
    document.getElementById("form-title").textContent = "Edit task";
    document.getElementById("task-submit").textContent = "Save changes";
    document.getElementById("cancel-edit").classList.remove("hidden");
    taskForm.scrollIntoView({ behavior: "smooth" });
}

function resetTaskForm() {
    taskForm.reset();
    taskForm.id.value = "";
    document.getElementById("form-title").textContent = "New task";
    document.getElementById("task-submit").textContent = "Add task";
    document.getElementById("cancel-edit").classList.add("hidden");
}

async function toggleDone(task, done) {
    // PUT replaces the whole task, so send every field with the new status.
    const data = {
        title: task.title,
        description: task.description,
        dueDate: task.dueDate,
        priority: task.priority,
        status: done ? "DONE" : "TODO",
    };
    try {
        await api(`/api/tasks/${task.id}`, { method: "PUT", body: JSON.stringify(data) });
        refresh();
    } catch (err) {
        taskError.textContent = err.message;
    }
}

async function deleteTask(id) {
    if (!confirm("Delete this task?")) return;
    try {
        await api(`/api/tasks/${id}`, { method: "DELETE" });
        refresh();
    } catch (err) {
        taskError.textContent = err.message;
    }
}

// ---------- small helpers ----------

function span(text, className) {
    const s = document.createElement("span");
    s.textContent = text;
    if (className) s.className = className;
    return s;
}

function capitalize(s) {
    return s.charAt(0) + s.slice(1).toLowerCase();
}

// "2027-01-05" -> "Jan 5, 2027". Parse as a local date so it doesn't shift by time zone.
function formatDate(iso) {
    const [y, m, d] = iso.split("-").map(Number);
    return new Date(y, m - 1, d).toLocaleDateString(undefined, { month: "short", day: "numeric", year: "numeric" });
}

// ---------- start ----------

if (localStorage.getItem(TOKEN_KEY)) {
    showTasks();
}
