const pages = [
    { id: "overview", label: "Overview", group: "Workspace", icon: "⌂" },
    { id: "customers", label: "Customers", group: "Manage", icon: "♧" },
    { id: "plans", label: "Plans", group: "Manage", icon: "◇" },
    { id: "subscriptions", label: "Subscriptions", group: "Manage", icon: "↻" },
    { id: "invoices", label: "Invoices", group: "Billing", icon: "▤" },
    { id: "payments", label: "Payments", group: "Billing", icon: "$" },
    { id: "integrations", label: "Integrations", group: "Workspace", icon: "↗" },
    { id: "settings", label: "Settings", group: "Workspace", icon: "⚙" }
];

const pageDetails = {
    customers: {
        title: "Customers",
        description: "Manage the people and businesses connected to your subscriptions.",
        action: "Add customer",
        columns: ["Customer", "Email", "Subscriptions", "Added", "Status"],
        emptyTitle: "No customers yet",
        emptyDescription: "Your customer records will appear here once customer management is available."
    },
    plans: {
        title: "Plans",
        description: "Organize your products, billing intervals, and price history.",
        action: "Create plan",
        columns: ["Plan", "Billing interval", "Price", "Customers", "Status"],
        emptyTitle: "No plans created",
        emptyDescription: "Your plans and prices will appear here once plan management is available."
    },
    subscriptions: {
        title: "Subscriptions",
        description: "Track customer subscriptions and their billing status.",
        action: "New subscription",
        columns: ["Customer", "Plan", "Period", "Next billing", "Status"],
        emptyTitle: "No subscriptions yet",
        emptyDescription: "Customer subscriptions will appear here when subscription management is available."
    },
    invoices: {
        title: "Invoices",
        description: "Review invoice status, due dates, and payment history.",
        action: "Create invoice",
        columns: ["Invoice", "Customer", "Issued", "Due date", "Amount", "Status"],
        emptyTitle: "No invoices to show",
        emptyDescription: "Invoices will appear here when billing and invoice services are available."
    },
    payments: {
        title: "Payments",
        description: "Monitor payment attempts and completed transactions.",
        action: "Create payment link",
        columns: ["Payment", "Invoice", "Customer", "Date", "Amount", "Status"],
        emptyTitle: "No payments to show",
        emptyDescription: "Payment attempts will appear here when payment processing is available."
    },
    integrations: {
        title: "Integrations",
        description: "Connect the tools you use to collect and manage payments.",
        action: "Connect Stripe",
        columns: null
    }
};

const nav = document.getElementById("navigation");
const content = document.getElementById("content");
const sectionLabel = document.getElementById("currentSection");
const sidebar = document.getElementById("sidebar");
const signInDialog = document.getElementById("signInDialog");
const signInForm = document.getElementById("signInForm");
const signInMessage = document.getElementById("signInMessage");
const signUpDialog = document.getElementById("signUpDialog");
const signUpForm = document.getElementById("signUpForm");
const signUpMessage = document.getElementById("signUpMessage");
const teamDialog = document.getElementById("teamDialog");
const teamUserForm = document.getElementById("teamUserForm");
const teamUserMessage = document.getElementById("teamUserMessage");
let activePage = "overview";
let registeredTenantSlug = "";
let registeredAdminEmail = "";
let currentSessionUser = null;

function escapeHtml(value) {
    return String(value).replace(/[&<>"']/g, character => ({
        "&": "&amp;",
        "<": "&lt;",
        ">": "&gt;",
        "\"": "&quot;",
        "'": "&#39;"
    })[character]);
}

function renderNavigation() {
    const groups = [...new Set(pages.map(page => page.group))];
    nav.innerHTML = groups.map(group => `<div class="nav-group">
        <div class="nav-group-label">${escapeHtml(group)}</div>
        ${pages.filter(page => page.group === group).map(page => `
            <button class="nav-link${page.id === activePage ? " active" : ""}" type="button"
                data-page="${page.id}" ${page.id === activePage ? 'aria-current="page"' : ""}>
                <span class="nav-icon" aria-hidden="true">${page.icon}</span><span>${escapeHtml(page.label)}</span>
            </button>`).join("")}
    </div>`).join("");
}

function heading(title, description, actionLabel = "") {
    return `<div class="page-heading">
        <div><h1>${escapeHtml(title)}</h1><p>${escapeHtml(description)}</p></div>
        ${actionLabel ? `<div class="heading-actions"><button class="button button-primary" type="button" data-not-implemented>
            <span aria-hidden="true">＋</span>${escapeHtml(actionLabel)}</button></div>` : ""}
    </div>`;
}

function emptyState(title, description, icon = "▤", actionLabel = "") {
    return `<div class="empty-state"><span class="empty-icon" aria-hidden="true">${icon}</span>
        <strong>${escapeHtml(title)}</strong><p>${escapeHtml(description)}</p>
        ${actionLabel ? `<button class="button button-quiet" type="button" data-not-implemented>${escapeHtml(actionLabel)}</button>` : ""}
    </div>`;
}

function renderOverview() {
    return `${heading("Overview", "Here's what's happening with your billing today.", "Create invoice")}
        <section class="stats-grid" aria-label="Billing summary">
            ${[
                ["Paid this month", "＄", "Awaiting payment service"],
                ["Outstanding", "◷", "Awaiting invoice service"],
                ["Active subscriptions", "↻", "Awaiting subscription service"],
                ["Past due", "!", "Awaiting billing service"]
            ].map(([label, icon, note]) => `<article class="stat-card">
                <div class="stat-top"><span>${label}</span><span class="stat-icon">${icon}</span></div>
                <div class="stat-value">—</div><span class="stat-note not-connected">${note}</span>
            </article>`).join("")}
        </section>
        <div class="dashboard-grid">
            <section class="panel">
                <div class="panel-header"><div><h2>Recent invoices</h2><p>Your latest billing activity</p></div>
                    <button class="text-button" type="button" data-page="invoices">View invoices →</button></div>
                <div class="table-wrap">
                    <table><thead><tr><th>Invoice</th><th>Customer</th><th>Due date</th><th>Amount</th><th>Status</th></tr></thead></table>
                </div>
                <div class="table-empty">${emptyState("No invoices yet", "Invoices will appear here when billing is set up.", "▤", "Create invoice")}</div>
            </section>
            <aside class="side-stack">
                <section class="setup-card">
                    <h2>Get your workspace ready</h2>
                    <p>Set up the essentials for managing your billing in one place.</p>
                    <button class="setup-item" type="button" data-page="customers"><span class="setup-check">○</span><div><strong>Add your first customer</strong><small>Customer directory</small></div></button>
                    <button class="setup-item" type="button" data-page="plans"><span class="setup-check">○</span><div><strong>Create a subscription plan</strong><small>Plans and pricing</small></div></button>
                    <button class="setup-item" type="button" data-page="integrations"><span class="setup-check">○</span><div><strong>Connect payment processing</strong><small>Stripe Connect</small></div></button>
                </section>
                <section class="panel access-card">
                    <h2>Account access</h2>
                    <div class="access-row"><span class="service-dot"></span><span>Credential verification</span><strong>Available</strong></div>
                    <button class="button button-quiet" type="button" data-open-sign-in>Test sign in</button>
                </section>
            </aside>
        </div>`;
}

function renderTablePage(pageId) {
    const page = pageDetails[pageId];
    const header = page.columns.map(column => `<th>${escapeHtml(column)}</th>`).join("");
    return `${heading(page.title, page.description, page.action)}
        <section class="panel page-panel">
            <div class="page-toolbar">
                <div class="toolbar-left">
                    <label class="search-box"><span aria-hidden="true">⌕</span>
                        <input type="search" placeholder="Search ${escapeHtml(page.title.toLowerCase())}" disabled aria-label="Search ${escapeHtml(page.title)}">
                    </label>
                    <button class="filter-button" type="button" data-not-implemented>All statuses⌄</button>
                </div>
                <span class="page-status">Service not implemented</span>
            </div>
            <div class="table-wrap"><table><thead><tr>${header}</tr></thead></table></div>
            <div class="table-empty">${emptyState(page.emptyTitle, page.emptyDescription, "▤", page.action)}</div>
        </section>`;
}

function renderIntegrations() {
    return `${heading(pageDetails.integrations.title, pageDetails.integrations.description, pageDetails.integrations.action)}
        <p class="page-description">Manage connections used to process and reconcile customer payments.</p>
        <div class="settings-grid">
            <article class="panel settings-card">
                <span class="settings-icon">↗</span><h2>Stripe Connect</h2>
                <p>Onboard your business, accept payments, and synchronize account readiness.</p>
                <span class="page-status">Not connected</span>
                <div style="margin-top: 14px"><button class="button button-quiet" type="button" data-not-implemented>Connect Stripe</button></div>
            </article>
            <article class="panel settings-card">
                <span class="settings-icon">⌁</span><h2>Webhook events</h2>
                <p>Receive payment updates and keep invoice and subscription statuses in sync.</p>
                <span class="page-status">Service not implemented</span>
                <div style="margin-top: 14px"><button class="button button-quiet" type="button" data-not-implemented>View events</button></div>
            </article>
        </div>`;
}

function renderSettings() {
    const cards = [
        ["Business profile", "Workspace name, billing address, country, currency, and timezone.", "Edit profile", "▧"],
        ["Team & access", "Invite team members and manage workspace roles.", "Manage team", "♙"],
        ["Notifications", "Choose which billing updates are sent to customers.", "Notification settings", "♧"],
        ["Audit activity", "Review sensitive changes and account activity.", "View activity", "◷"]
    ];
    return `${heading("Settings", "Manage your workspace preferences and account access.")}
        <div class="settings-grid">${cards.map(([title, description, action, icon]) => `<article class="panel settings-card">
            <span class="settings-icon">${icon}</span><h2>${title}</h2><p>${description}</p>
            <button class="button button-quiet" type="button" ${title === "Team & access"
                ? 'data-open-team-dialog'
                : "data-not-implemented"}>${action}</button>
        </article>`).join("")}</div>`;
}

function renderPage(pageId) {
    activePage = pages.some(page => page.id === pageId) ? pageId : "overview";
    const page = pages.find(item => item.id === activePage);
    sectionLabel.textContent = page.label;
    renderNavigation();
    if (activePage === "overview") content.innerHTML = renderOverview();
    else if (activePage === "integrations") content.innerHTML = renderIntegrations();
    else if (activePage === "settings") content.innerHTML = renderSettings();
    else content.innerHTML = renderTablePage(activePage);
}

function openSignIn() {
    signInMessage.textContent = "";
    signInMessage.className = "form-message";
    signInDialog.showModal();
}

function openSignUp() {
    signInDialog.close();
    signUpForm.reset();
    signUpForm.hidden = false;
    document.getElementById("signUpSuccess").hidden = true;
    signUpMessage.textContent = "";
    signUpMessage.className = "form-message";
    signUpDialog.showModal();
}

function updateSessionUI(user) {
    currentSessionUser = user;
    const name = document.getElementById("userDisplayName");
    const role = document.getElementById("userDisplayRole");
    const userButton = document.getElementById("openSignIn");
    const topButton = document.getElementById("openSignInTop");
    if (user) {
        name.textContent = `User ${String(user.user_id).slice(0, 8)}`;
        role.textContent = user.user_role.replaceAll("_", " ");
        userButton.textContent = "↗";
        userButton.setAttribute("aria-label", "Sign out");
        topButton.textContent = "Sign out";
    } else {
        name.textContent = "Workspace user";
        role.textContent = "Not signed in";
        userButton.textContent = "↗";
        userButton.setAttribute("aria-label", "Sign in");
        topButton.textContent = "Sign in";
    }
}

async function restoreSession() {
    try {
        let response = await fetch("/api/auth/me");
        if (response.status === 401) {
            const refreshResponse = await fetch("/api/auth/refresh", { method: "POST" });
            if (!refreshResponse.ok) return;
            response = await fetch("/api/auth/me");
        }
        if (response.ok) updateSessionUI(await response.json());
    } catch (error) {
        console.error("Could not restore the authentication session.", error);
    }
}

async function signOut() {
    const response = await fetch("/api/auth/logout", { method: "POST" });
    if (!response.ok) throw new Error("Sign out failed.");
    updateSessionUI(null);
}

nav.addEventListener("click", event => {
    const button = event.target.closest("[data-page]");
    if (!button) return;
    renderPage(button.dataset.page);
    sidebar.classList.remove("open");
    document.getElementById("menuToggle").setAttribute("aria-expanded", "false");
});

document.querySelector(".brand").addEventListener("click", event => {
    event.preventDefault();
    renderPage("overview");
});

document.getElementById("openSignIn").addEventListener("click", () => {
    if (currentSessionUser) {
        signOut().catch(error => window.alert(error.message));
    } else {
        openSignIn();
    }
});
document.getElementById("openSignInTop").addEventListener("click", () => {
    if (currentSessionUser) {
        signOut().catch(error => window.alert(error.message));
    } else {
        openSignIn();
    }
});
document.getElementById("openSignUp").addEventListener("click", openSignUp);
document.getElementById("bannerSignIn").addEventListener("click", () => {
    document.getElementById("tenantSlug").value = registeredTenantSlug;
    document.getElementById("email").value = registeredAdminEmail;
    openSignIn();
});
document.getElementById("continueToSignIn").addEventListener("click", () => {
    signUpDialog.close();
    document.getElementById("tenantSlug").value = registeredTenantSlug;
    document.getElementById("email").value = registeredAdminEmail;
    openSignIn();
});
document.getElementById("menuToggle").addEventListener("click", event => {
    const isOpen = sidebar.classList.toggle("open");
    event.currentTarget.setAttribute("aria-expanded", String(isOpen));
});

content.addEventListener("click", event => {
    if (event.target.closest("[data-open-team-dialog]")) {
        if (!currentSessionUser) {
            openSignIn();
            return;
        }
        if (currentSessionUser.user_role !== "TENANT_ADMIN") {
            window.alert("You are not an admin. Only tenant admins can manage team members.");
            return;
        }
        teamUserForm.reset();
        teamUserMessage.textContent = "";
        teamUserMessage.className = "form-message";
        teamDialog.showModal();
        return;
    }
    const pageButton = event.target.closest("[data-page]");
    if (pageButton) {
        renderPage(pageButton.dataset.page);
        return;
    }
    if (event.target.closest("[data-open-sign-in]")) {
        openSignIn();
    }
});

document.getElementById("cancelTeamUser").addEventListener("click", () => teamDialog.close());

document.addEventListener("click", event => {
    if (event.target.closest("[data-not-implemented]")) {
        window.alert("Not implemented yet");
    }
});

signUpForm.addEventListener("submit", async event => {
    event.preventDefault();
    const submit = document.getElementById("signUpSubmit");
    const formData = new FormData(signUpForm);
    if (formData.get("password") !== formData.get("confirmPassword")) {
        signUpMessage.textContent = "Passwords do not match.";
        signUpMessage.className = "form-message error";
        return;
    }

    const request = {
        tenantName: formData.get("tenantName"),
        tenantSlug: formData.get("tenantSlug"),
        tenantEmail: formData.get("tenantEmail"),
        country: formData.get("country"),
        currency: formData.get("currency"),
        timezone: formData.get("timezone"),
        adminEmail: formData.get("adminEmail"),
        password: formData.get("password")
    };
    registeredTenantSlug = request.tenantSlug.trim().toLowerCase();
    registeredAdminEmail = request.adminEmail.trim();

    submit.disabled = true;
    submit.textContent = "Creating workspace…";
    signUpMessage.textContent = "";
    signUpMessage.className = "form-message";

    try {
        const response = await fetch("/api/tenants/register", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify(request)
        });
        const result = await response.json();
        if (!response.ok) throw new Error(result.message || "Workspace registration failed.");

        document.getElementById("resultSlug").textContent = registeredTenantSlug;
        document.getElementById("resultTenantId").textContent = result.tenantId;
        document.getElementById("resultAdminId").textContent = result.adminUserId;
        document.getElementById("registeredWorkspace").textContent = request.tenantName.trim();
        document.getElementById("registeredTenantId").textContent = result.tenantId;
        document.getElementById("registeredAdminId").textContent = result.adminUserId;
        document.getElementById("registrationBanner").hidden = false;
        document.getElementById("workspaceName").textContent = request.tenantName.trim();
        document.getElementById("workspaceHint").textContent = "Registration complete";
        document.getElementById("signUpPassword").value = "";
        document.getElementById("confirmPassword").value = "";
        signUpForm.hidden = true;
        document.getElementById("signUpSuccess").hidden = false;
    } catch (error) {
        signUpMessage.textContent = error instanceof TypeError
            ? "Could not reach the registration service. Check that the application is running."
            : error.message;
        signUpMessage.className = "form-message error";
    } finally {
        submit.disabled = false;
        submit.textContent = "Create workspace";
    }
});

signInForm.addEventListener("submit", async event => {
    event.preventDefault();
    const submit = document.getElementById("signInSubmit");
    const formData = new FormData(signInForm);
    const request = {
        tenantSlug: formData.get("tenantSlug"),
        email: formData.get("email"),
        password: formData.get("password")
    };

    submit.disabled = true;
    submit.textContent = "Signing in…";
    signInMessage.textContent = "";
    signInMessage.className = "form-message";

    try {
        const response = await fetch("/api/auth/sign-in", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify(request)
        });
        const result = await response.json();
        if (!response.ok) throw new Error(result.message || "Sign-in failed.");
        updateSessionUI(result);
        signInMessage.textContent = `Signed in successfully as ${result.user_role.replaceAll("_", " ")}.`;
        signInMessage.className = "form-message success";
        signInForm.reset();
        window.setTimeout(() => signInDialog.close(), 700);
    } catch (error) {
        signInMessage.textContent = error instanceof TypeError
            ? "Could not reach the sign-in service. Check that the application is running."
            : error.message;
        signInMessage.className = "form-message error";
    } finally {
        submit.disabled = false;
        submit.textContent = "Sign in";
    }
});

teamUserForm.addEventListener("submit", async event => {
    event.preventDefault();
    if (!currentSessionUser || currentSessionUser.user_role !== "TENANT_ADMIN") {
        teamUserMessage.textContent = "Only tenant administrators can create team members.";
        teamUserMessage.className = "form-message error";
        return;
    }

    const submit = document.getElementById("teamUserSubmit");
    const formData = new FormData(teamUserForm);
    const request = {
        email: formData.get("email"),
        password: formData.get("password"),
        role: formData.get("role")
    };

    submit.disabled = true;
    submit.textContent = "Creating user…";
    teamUserMessage.textContent = "";
    teamUserMessage.className = "form-message";

    try {
        const csrfResponse = await fetch("/api/auth/csrf");
        if (!csrfResponse.ok) throw new Error("Could not verify the request. Please try again.");
        const csrf = await csrfResponse.json();
        const response = await fetch("/api/users", {
            method: "POST",
            headers: {
                "Content-Type": "application/json",
                "X-XSRF-TOKEN": csrf.token
            },
            body: JSON.stringify(request)
        });
        if (!response.ok) {
            const result = await response.json().catch(() => ({}));
            const message = response.status === 403
                ? "Only tenant administrators can create team members."
                : result.message || "Could not create the user.";
            throw new Error(message);
        }

        const result = await response.json();
        teamUserForm.reset();
        teamUserMessage.textContent =
            `Created ${result.email} as ${result.role.replaceAll("_", " ")}.`;
        teamUserMessage.className = "form-message success";
    } catch (error) {
        teamUserMessage.textContent = error instanceof TypeError
            ? "Could not reach the user service. Check that the application is running."
            : error.message;
        teamUserMessage.className = "form-message error";
    } finally {
        submit.disabled = false;
        submit.textContent = "Create user";
    }
});

renderPage("overview");
restoreSession();
