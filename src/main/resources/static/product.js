const pages = [
    { id: "overview", label: "Overview", group: "Workspace", icon: "⌂" },
    { id: "customers", label: "Customers", group: "Manage", icon: "♧" },
    { id: "plans", label: "Plans", group: "Manage", icon: "◇" },
    { id: "subscriptions", label: "Subscriptions", group: "Manage", icon: "↻" },
    { id: "invoices", label: "Invoices", group: "Billing", icon: "▤" },
    { id: "payments", label: "Payments", group: "Billing", icon: "$" },
    { id: "integrations", label: "Integrations", group: "Workspace", icon: "↗" },
    { id: "audit-logs", label: "Audit logs", group: "Workspace", icon: "◷", role: "TENANT_MANAGER" },
    { id: "settings", label: "Settings", group: "Workspace", icon: "⚙" }
];

const pageDetails = {
    customers: {
        title: "Customers",
        description: "Manage the people and businesses connected to your subscriptions.",
        action: "Add customer"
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
        action: "New subscription"
    },
    invoices: {
        title: "Invoices",
        description: "Review subscription invoices, due dates, and payment status."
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
const passwordResetRequestDialog = document.getElementById("passwordResetRequestDialog");
const passwordResetRequestForm = document.getElementById("passwordResetRequestForm");
const passwordResetDialog = document.getElementById("passwordResetDialog");
const passwordResetForm = document.getElementById("passwordResetForm");
const signUpDialog = document.getElementById("signUpDialog");
const signUpForm = document.getElementById("signUpForm");
const signUpMessage = document.getElementById("signUpMessage");
const teamDialog = document.getElementById("teamDialog");
const teamUserForm = document.getElementById("teamUserForm");
const teamUserMessage = document.getElementById("teamUserMessage");
const customerDialog = document.getElementById("customerDialog");
const customerForm = document.getElementById("customerForm");
const subscriptionDialog = document.getElementById("subscriptionDialog");
const subscriptionForm = document.getElementById("subscriptionForm");
const priceChangeDialog = document.getElementById("priceChangeDialog");
const priceChangeForm = document.getElementById("priceChangeForm");
const planDialog = document.getElementById("planDialog");
const planForm = document.getElementById("planForm");
const priceDialog = document.getElementById("priceDialog");
const priceForm = document.getElementById("priceForm");
let activePage = "overview";
let registeredTenantSlug = "";
let registeredAdminEmail = "";
let currentSessionUser = null;
let customerRecords = [];
let editingCustomerId = null;
let subscriptionRecords = [];
let invoiceRecords = [];
let selectedSubscriptionId = null;
let planRecords = [];
let editingPlanId = null;
let selectedPlanId = null;
let auditLogPage = 0;
let passwordResetToken = null;
const auditLogPageSize = 50;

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
    const availablePages = pages.filter(canAccessPage);
    const groups = [...new Set(availablePages.map(page => page.group))];
    nav.innerHTML = groups.map(group => `<div class="nav-group">
        <div class="nav-group-label">${escapeHtml(group)}</div>
        ${availablePages.filter(page => page.group === group).map(page => `
            <button class="nav-link${page.id === activePage ? " active" : ""}" type="button"
                data-page="${page.id}" ${page.id === activePage ? 'aria-current="page"' : ""}>
                <span class="nav-icon" aria-hidden="true">${page.icon}</span><span>${escapeHtml(page.label)}</span>
            </button>`).join("")}
    </div>`).join("");
}

function canAccessPage(page) {
    if (currentSessionUser?.user_role === "TENANT_ACCOUNTANT") {
        return page.id === "invoices";
    }
    return !page.role || currentSessionUser?.user_role === page.role;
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

async function apiErrorMessage(response, fallback) {
    if (response.status === 401) return "Sign in to continue.";
    if (response.status === 403) return "You do not have permission to perform this action.";
    try {
        const result = await response.json();
        return result.message || fallback;
    } catch {
        return fallback;
    }
}

async function fetchWithCsrf(url, options) {
    const csrfResponse = await fetch("/api/auth/csrf");
    if (!csrfResponse.ok) {
        throw new Error(await apiErrorMessage(csrfResponse, "Could not verify the request."));
    }
    const csrf = await csrfResponse.json();
    return fetch(url, {
        ...options,
        headers: {
            ...options.headers,
            "X-XSRF-TOKEN": csrf.token
        }
    });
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

function renderCustomerPage() {
    content.innerHTML = `<div class="page-heading">
            <div><h1>Customers</h1><p>Manage the people and businesses connected to your subscriptions.</p></div>
            <div class="heading-actions">
                <button class="button button-primary" type="button" data-create-customer>
                    <span aria-hidden="true">＋</span>Add customer
                </button>
            </div>
        </div>
        <section class="panel page-panel">
            <div class="page-toolbar">
                <span class="page-status" id="customersStatus" role="status">Loading customers…</span>
                <button class="button button-quiet button-small" type="button" data-refresh-customers>Refresh</button>
            </div>
            <div class="table-wrap">
                <table class="customer-table">
                    <thead><tr>
                        <th>Customer</th><th>Email</th><th>Phone</th>
                        <th>Company</th><th>Status</th><th>Actions</th>
                    </tr></thead>
                    <tbody id="customerRows"><tr><td colspan="6">Loading customers…</td></tr></tbody>
                </table>
            </div>
        </section>`;
    void loadCustomers();
}

async function loadCustomers() {
    try {
        const response = await fetch("/api/customers");
        if (!response.ok) {
            throw new Error(await apiErrorMessage(response, "Could not load customers."));
        }
        const customers = await response.json();
        if (activePage !== "customers") return;
        customerRecords = customers;
        renderCustomerRows();
        const status = document.getElementById("customersStatus");
        status.classList.remove("plan-error");
        status.textContent = `${customers.length} ${customers.length === 1 ? "customer" : "customers"}`;
    } catch (error) {
        if (activePage !== "customers") return;
        document.getElementById("customersStatus").textContent = error.message;
        document.getElementById("customersStatus").classList.add("plan-error");
        document.getElementById("customerRows").innerHTML =
            `<tr><td colspan="6" class="plan-empty">Sign in to load customers in this workspace.</td></tr>`;
    }
}

function renderCustomerRows() {
    const rows = document.getElementById("customerRows");
    if (!rows) return;
    if (customerRecords.length === 0) {
        rows.innerHTML = `<tr><td colspan="6" class="plan-empty">
            No customers yet. Add a customer to get started.</td></tr>`;
        return;
    }

    rows.innerHTML = customerRecords.map(customer => {
        const isActive = customer.status === "ACTIVE";
        const actions = `<button class="button button-quiet button-small" type="button"
                data-edit-customer="${escapeHtml(customer.id)}">Edit</button>
            ${isActive ? `<button class="button button-quiet button-small" type="button"
                data-archive-customer="${escapeHtml(customer.id)}">Archive</button>` : ""}`;
        return `<tr>
            <td>${escapeHtml(`${customer.firstName} ${customer.lastName}`)}</td>
            <td>${escapeHtml(customer.email)}</td>
            <td>${escapeHtml(customer.phone || "—")}</td>
            <td>${escapeHtml(customer.companyName || "—")}</td>
            <td><span class="status-chip ${isActive ? "paid" : "neutral"}">${escapeHtml(customer.status)}</span></td>
            <td><div class="customer-actions">${actions}</div></td>
        </tr>`;
    }).join("");
}

function renderSubscriptionPage() {
    content.innerHTML = `<div class="page-heading">
            <div><h1>Subscriptions</h1><p>Manage customer billing periods, plan prices, and cancellations.</p></div>
            <div class="heading-actions">
                <button class="button button-primary" type="button" data-create-subscription>
                    <span aria-hidden="true">＋</span>New subscription
                </button>
            </div>
        </div>
        <section class="panel page-panel">
            <div class="page-toolbar">
                <span class="page-status" id="subscriptionsStatus" role="status">Loading subscriptions…</span>
                <button class="button button-quiet button-small" type="button" data-refresh-subscriptions>Refresh</button>
            </div>
            <div class="table-wrap">
                <table class="subscriptions-table">
                    <thead><tr>
                        <th>Customer</th><th>Plan</th><th>Price</th><th>Billing period</th>
                        <th>Next billing</th><th>Status</th><th>Actions</th>
                    </tr></thead>
                    <tbody id="subscriptionRows"><tr><td colspan="7">Loading subscriptions…</td></tr></tbody>
                </table>
            </div>
        </section>`;
    void loadSubscriptions();
}

function renderInvoicePage() {
    content.innerHTML = `<div class="page-heading">
            <div><h1>Invoices</h1><p>Review subscription invoices, due dates, and payment status.</p></div>
        </div>
        <section class="panel page-panel">
            <div class="page-toolbar">
                <span class="page-status" id="invoicesStatus" role="status">Loading invoices…</span>
                <button class="button button-quiet button-small" type="button" data-refresh-invoices>Refresh</button>
            </div>
            <div class="table-wrap">
                <table class="subscriptions-table">
                    <thead><tr>
                        <th>Invoice</th><th>Customer</th><th>Issued</th>
                        <th>Due date</th><th>Amount</th><th>Status</th>
                    </tr></thead>
                    <tbody id="invoiceRows"><tr><td colspan="6">Loading invoices…</td></tr></tbody>
                </table>
            </div>
        </section>`;
    void loadInvoices();
}

async function loadInvoices() {
    try {
        const response = await fetch("/api/invoices");
        if (!response.ok) {
            throw new Error(await apiErrorMessage(response, "Could not load invoices."));
        }
        const invoices = await response.json();
        if (activePage !== "invoices") return;
        invoiceRecords = invoices;
        renderInvoiceRows();
        const status = document.getElementById("invoicesStatus");
        status.classList.remove("plan-error");
        status.textContent = `${invoices.length} ${invoices.length === 1 ? "invoice" : "invoices"}`;
    } catch (error) {
        if (activePage !== "invoices") return;
        document.getElementById("invoicesStatus").textContent = error.message;
        document.getElementById("invoicesStatus").classList.add("plan-error");
        document.getElementById("invoiceRows").innerHTML =
            `<tr><td colspan="6" class="plan-empty">Sign in to load invoices in this workspace.</td></tr>`;
    }
}

function renderInvoiceRows() {
    const rows = document.getElementById("invoiceRows");
    if (!rows) return;
    if (invoiceRecords.length === 0) {
        rows.innerHTML = `<tr><td colspan="6" class="plan-empty">
            No invoices yet. Creating a subscription creates its first invoice.</td></tr>`;
        return;
    }

    rows.innerHTML = invoiceRecords.map(invoice => {
        const statusClass = {
            OPEN: "pending",
            DRAFT: "pending",
            PAID: "paid",
            OVERDUE: "overdue",
            VOID: "neutral"
        }[invoice.status] || "neutral";
        return `<tr>
            <td><strong>${escapeHtml(invoice.invoiceNumber)}</strong></td>
            <td>${escapeHtml(invoice.customerName)}</td>
            <td>${escapeHtml(formatPlanDate(invoice.issuedAt))}</td>
            <td>${escapeHtml(formatPlanDate(invoice.dueDate))}</td>
            <td>${escapeHtml(formatPlanPrice({
                amountMinor: invoice.totalMinor,
                currency: invoice.currency
            }))}</td>
            <td><span class="status-chip ${statusClass}">${escapeHtml(invoice.status)}</span></td>
        </tr>`;
    }).join("");
}

async function loadSubscriptions() {
    try {
        const responses = await Promise.all([
            fetch("/api/subscriptions"),
            fetch("/api/customers"),
            fetch("/api/plans")
        ]);
        for (const response of responses) {
            if (!response.ok) {
                throw new Error(await apiErrorMessage(response, "Could not load subscription data."));
            }
        }
        const [subscriptions, customers, plans] = await Promise.all(
            responses.map(response => response.json()));
        if (activePage !== "subscriptions") return;
        subscriptionRecords = subscriptions;
        customerRecords = customers;
        planRecords = plans;
        renderSubscriptionRows();
        const status = document.getElementById("subscriptionsStatus");
        status.classList.remove("plan-error");
        status.textContent =
            `${subscriptions.length} ${subscriptions.length === 1 ? "subscription" : "subscriptions"}`;
    } catch (error) {
        if (activePage !== "subscriptions") return;
        document.getElementById("subscriptionsStatus").textContent = error.message;
        document.getElementById("subscriptionsStatus").classList.add("plan-error");
        document.getElementById("subscriptionRows").innerHTML =
            `<tr><td colspan="7" class="plan-empty">Sign in to load subscriptions in this workspace.</td></tr>`;
    }
}

function renderSubscriptionRows() {
    const rows = document.getElementById("subscriptionRows");
    if (!rows) return;
    if (subscriptionRecords.length === 0) {
        rows.innerHTML = `<tr><td colspan="7" class="plan-empty">
            No subscriptions yet. Create one for an active customer and plan.</td></tr>`;
        return;
    }

    rows.innerHTML = subscriptionRecords.map(subscription => {
        const canCancel = ["ACTIVE", "PAST_DUE"].includes(subscription.status);
        const plan = planRecords.find(item => item.id === subscription.planId);
        const canChangePrice = subscription.status === "ACTIVE"
            && !subscription.cancelAtPeriodEnd
            && plan?.active;
        const billingUnit = {
            DAILY: "day",
            WEEKLY: "week",
            MONTHLY: "month",
            YEARLY: "year"
        }[subscription.billingInterval] || subscription.billingInterval.toLowerCase();
        const billingPeriod =
            `Every ${subscription.intervalCount} ${billingUnit}${subscription.intervalCount === 1 ? "" : "s"}`;
        const statusClass = {
            ACTIVE: "paid",
            PENDING: "pending",
            PAST_DUE: "overdue",
            CANCELED: "neutral"
        }[subscription.status] || "neutral";
        const scheduledPrice = subscription.scheduledPrice
            ? `<small class="subscription-note">Then ${escapeHtml(formatPlanPrice(subscription.scheduledPrice))} from ${escapeHtml(formatPlanDate(subscription.currentPeriodEnd))}</small>`
            : "";
        let actions = "";
        if (canChangePrice) {
            actions += `<button class="button button-quiet button-small" type="button"
                data-change-subscription-price="${escapeHtml(subscription.id)}">Change price</button>`;
        }
        if (canCancel) {
            actions += subscription.cancelAtPeriodEnd
                ? `<button class="button button-quiet button-small" type="button"
                    data-toggle-subscription-cancel="false" data-subscription-id="${escapeHtml(subscription.id)}">Keep active</button>`
                : `<button class="button button-quiet button-small" type="button"
                    data-toggle-subscription-cancel="true" data-subscription-id="${escapeHtml(subscription.id)}">Cancel at period end</button>
                    <button class="button button-quiet button-small" type="button"
                    data-cancel-subscription="${escapeHtml(subscription.id)}">Cancel now</button>`;
        }
        return `<tr>
            <td><strong>${escapeHtml(subscription.customerName)}</strong>
                <small class="subscription-note">${escapeHtml(subscription.customerEmail)}</small>
            </td>
            <td>${escapeHtml(subscription.planName)}<small class="subscription-note">${escapeHtml(billingPeriod)}</small></td>
            <td>${escapeHtml(formatPlanPrice(subscription.currentPrice))}${scheduledPrice}</td>
            <td>${escapeHtml(formatPlanDate(subscription.currentPeriodStart))}<small class="subscription-note">to ${escapeHtml(formatPlanDate(subscription.currentPeriodEnd))}</small></td>
            <td>${escapeHtml(formatPlanDate(subscription.nextBillingDate))}</td>
            <td><span class="status-chip ${statusClass}">${escapeHtml(subscription.status)}</span>
                ${subscription.cancelAtPeriodEnd ? `<small class="subscription-note">Cancellation scheduled</small>` : ""}
            </td>
            <td><div class="subscription-actions">${actions || "—"}</div></td>
        </tr>`;
    }).join("");
}

function renderPlanPage() {
    content.innerHTML = `<div class="page-heading">
            <div><h1>Plans</h1><p>Organize your products, billing intervals, and price history.</p></div>
            <div class="heading-actions">
                <button class="button button-primary" type="button" data-create-plan>
                    <span aria-hidden="true">＋</span>Create plan
                </button>
            </div>
        </div>
        <section class="panel page-panel">
            <div class="page-toolbar">
                <span class="page-status" id="plansStatus" role="status">Loading plans…</span>
                <button class="button button-quiet button-small" type="button" data-refresh-plans>Refresh</button>
            </div>
            <div class="table-wrap">
                <table class="plans-table">
                    <thead><tr>
                        <th>Plan</th><th>Billing interval</th><th>Current price</th>
                        <th>Price history</th><th>Status</th><th>Actions</th>
                    </tr></thead>
                    <tbody id="planRows"><tr><td colspan="6">Loading plans…</td></tr></tbody>
                </table>
            </div>
        </section>`;
    void loadPlans();
}

async function loadPlans() {
    try {
        const response = await fetch("/api/plans");
        if (!response.ok) {
            throw new Error(await apiErrorMessage(response, "Could not load plans."));
        }
        const plans = await response.json();
        if (activePage !== "plans") return;
        planRecords = plans;
        renderPlanRows();
        const status = document.getElementById("plansStatus");
        status.classList.remove("plan-error");
        status.textContent = `${plans.length} ${plans.length === 1 ? "plan" : "plans"}`;
    } catch (error) {
        if (activePage !== "plans") return;
        document.getElementById("plansStatus").textContent = error.message;
        document.getElementById("plansStatus").classList.add("plan-error");
        document.getElementById("planRows").innerHTML =
            `<tr><td colspan="6" class="plan-empty">Sign in to load and manage your plans.</td></tr>`;
    }
}

function renderPlanRows() {
    const rows = document.getElementById("planRows");
    if (!rows) return;
    if (planRecords.length === 0) {
        rows.innerHTML = `<tr><td colspan="6" class="plan-empty">
            No plans yet. Create a plan, then add its first price.</td></tr>`;
        return;
    }

    rows.innerHTML = planRecords.map(plan => {
        const prices = plan.prices || [];
        const currentPrice = plan.currentPrice
            ? formatPlanPrice(plan.currentPrice)
            : "No active price";
        const intervalUnit = {
            DAILY: "day",
            WEEKLY: "week",
            MONTHLY: "month",
            YEARLY: "year"
        }[plan.billingInterval] || plan.billingInterval.toLowerCase();
        const interval = `${plan.intervalCount} ${intervalUnit}${plan.intervalCount === 1 ? "" : "s"}`;
        const history = prices.length
            ? `<details class="price-history"><summary>${prices.length} ${prices.length === 1 ? "price" : "prices"}</summary>
                <ul>${prices.map(price => `<li>
                    <strong>${formatPlanPrice(price)}</strong>
                    <span>From ${formatPlanDate(price.effectiveFrom)}</span>
                    <span>Until ${price.effectiveUntil ? formatPlanDate(price.effectiveUntil) : "No end date"}</span>
                </li>`).join("")}</ul></details>`
            : "No prices";
        return `<tr>
            <td><strong>${escapeHtml(plan.name)}</strong>
                ${plan.description ? `<small class="plan-description">${escapeHtml(plan.description)}</small>` : ""}
            </td>
            <td>Every ${escapeHtml(interval)}</td>
            <td>${escapeHtml(currentPrice)}</td>
            <td>${history}</td>
            <td><span class="status-chip ${plan.active ? "paid" : "neutral"}">${plan.active ? "Active" : "Inactive"}</span></td>
            <td><div class="plan-actions">
                <button class="button button-quiet button-small" type="button" data-edit-plan="${escapeHtml(plan.id)}">Edit</button>
                ${plan.active ? `<button class="button button-quiet button-small" type="button" data-add-plan-price="${escapeHtml(plan.id)}">Add price</button>
                    <button class="button button-quiet button-small" type="button" data-deactivate-plan="${escapeHtml(plan.id)}">Deactivate</button>` : ""}
            </div></td>
        </tr>`;
    }).join("");
}

function formatPlanPrice(price) {
    const formatter = new Intl.NumberFormat(undefined, {
        style: "currency",
        currency: price.currency
    });
    const fractionDigits = formatter.resolvedOptions().maximumFractionDigits;
    return formatter.format(price.amountMinor / (10 ** fractionDigits));
}

function formatPlanDate(value) {
    return new Intl.DateTimeFormat(undefined, {
        dateStyle: "medium",
        timeStyle: "short"
    }).format(new Date(value));
}

function renderIntegrations() {
    return `${heading(pageDetails.integrations.title, pageDetails.integrations.description)}
        <p class="page-description">Manage connections used to process and reconcile customer payments.</p>
        <div class="settings-grid">
            <article class="panel settings-card">
                <span class="settings-icon">↗</span><h2>Stripe Connect</h2>
                <p>Onboard your business, accept payments, and synchronize account readiness.</p>
                <span class="page-status" id="stripeAccountStatus">Checking connection…</span>
                <p class="form-message" id="stripeConnectionMessage" aria-live="polite"></p>
                <div style="margin-top: 14px"><button class="button button-quiet" type="button" data-connect-stripe>
                    Connect Stripe</button></div>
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
    ];
    if (currentSessionUser?.user_role === "TENANT_MANAGER") {
        cards.push(["Audit activity", "Review sensitive changes and account activity.", "View activity", "◷"]);
    }
    return `${heading("Settings", "Manage your workspace preferences and account access.")}
        <div class="settings-grid">${cards.map(([title, description, action, icon]) => `<article class="panel settings-card">
            <span class="settings-icon">${icon}</span><h2>${title}</h2><p>${description}</p>
            <button class="button button-quiet" type="button" ${title === "Team & access"
                ? 'data-open-team-dialog'
                : title === "Audit activity"
                    ? 'data-open-audit-logs'
                : "data-not-implemented"}>${action}</button>
        </article>`).join("")}</div>`;
}

function renderPage(pageId) {
    const requestedPage = pages.find(page => page.id === pageId);
    activePage = requestedPage && canAccessPage(requestedPage)
        ? pageId
        : currentSessionUser?.user_role === "TENANT_ACCOUNTANT"
            ? "invoices"
            : "overview";
    const page = pages.find(item => item.id === activePage);
    sectionLabel.textContent = page.label;
    renderNavigation();
    if (activePage === "overview") content.innerHTML = renderOverview();
    else if (activePage === "integrations") {
        content.innerHTML = renderIntegrations();
        void loadStripeStatus();
    }
    else if (activePage === "settings") content.innerHTML = renderSettings();
    else if (activePage === "customers") renderCustomerPage();
    else if (activePage === "plans") renderPlanPage();
    else if (activePage === "subscriptions") renderSubscriptionPage();
    else if (activePage === "invoices") renderInvoicePage();
    else if (activePage === "audit-logs") renderAuditLogPage();
    else content.innerHTML = renderTablePage(activePage);
}

function renderAuditLogPage() {
    content.innerHTML = `${heading(
        "Audit logs",
        "Review actions recorded for this tenant workspace."
    )}
        <section class="panel page-panel">
            <div class="page-toolbar">
                <span class="page-status" id="auditLogsStatus" role="status">Loading audit logs…</span>
                <button class="button button-quiet button-small" type="button" data-refresh-audit-logs>
                    Refresh
                </button>
            </div>
            <div class="table-wrap">
                <table class="audit-table">
                    <thead><tr>
                        <th>Date</th><th>Actor</th><th>Action</th>
                        <th>Entity</th><th>Entity ID</th><th>Details</th>
                    </tr></thead>
                    <tbody id="auditLogRows">
                        <tr><td colspan="6">Loading audit logs…</td></tr>
                    </tbody>
                </table>
            </div>
            <div class="page-toolbar audit-pagination">
                <span id="auditLogsPageStatus" aria-live="polite"></span>
                <div class="toolbar-right">
                    <button class="button button-quiet button-small" type="button"
                        data-audit-previous disabled>Previous</button>
                    <button class="button button-quiet button-small" type="button"
                        data-audit-next disabled>Next</button>
                </div>
            </div>
        </section>`;
    void loadAuditLogs();
}

async function loadAuditLogs() {
    const rows = document.getElementById("auditLogRows");
    const status = document.getElementById("auditLogsStatus");
    if (!rows || !status) return;

    try {
        const response = await fetch(
            `/api/audit-logs?page=${auditLogPage}&size=${auditLogPageSize}`);
        if (!response.ok) {
            throw new Error(await apiErrorMessage(response, "Could not load audit logs."));
        }
        const result = await response.json();
        if (activePage !== "audit-logs") return;

        const logs = Array.isArray(result.content) ? result.content : [];
        status.classList.remove("plan-error");
        status.textContent = `${result.totalElements} ${
            result.totalElements === 1 ? "event" : "events"
        }`;
        rows.innerHTML = logs.length === 0
            ? `<tr><td colspan="6" class="plan-empty">No audit activity has been recorded yet.</td></tr>`
            : logs.map(renderAuditLogRow).join("");

        const pageStatus = document.getElementById("auditLogsPageStatus");
        const previousButton = content.querySelector("[data-audit-previous]");
        const nextButton = content.querySelector("[data-audit-next]");
        const totalPages = Number(result.totalPages) || 0;
        pageStatus.textContent = totalPages === 0
            ? "Page 0 of 0"
            : `Page ${result.page + 1} of ${totalPages}`;
        previousButton.disabled = result.page <= 0;
        nextButton.disabled = result.page + 1 >= totalPages;
    } catch (error) {
        if (activePage !== "audit-logs") return;
        status.textContent = "Could not load audit logs.";
        status.classList.add("plan-error");
        rows.innerHTML = `<tr><td colspan="6" class="plan-empty">${escapeHtml(error.message)}</td></tr>`;
        document.getElementById("auditLogsPageStatus").textContent = "";
    }
}

function renderAuditLogRow(log) {
    const timestamp = new Date(log.createdAt);
    const displayTime = Number.isNaN(timestamp.getTime())
        ? "—"
        : timestamp.toLocaleString();
    const entityId = log.entityId || "—";
    const shortEntityId = entityId.length > 12
        ? `${entityId.slice(0, 8)}…`
        : entityId;
    const states = [
        log.beforeState ? `<div><strong>Before</strong><pre>${escapeHtml(log.beforeState)}</pre></div>` : "",
        log.afterState ? `<div><strong>After</strong><pre>${escapeHtml(log.afterState)}</pre></div>` : ""
    ].filter(Boolean).join("");

    return `<tr>
        <td>${escapeHtml(displayTime)}</td>
        <td>${escapeHtml(log.actorEmail || "System")}</td>
        <td><span class="audit-action">${escapeHtml(log.action)}</span></td>
        <td>${escapeHtml(log.entityType)}</td>
        <td title="${escapeHtml(entityId)}"><code>${escapeHtml(shortEntityId)}</code></td>
        <td>${states
            ? `<details class="audit-details"><summary>View</summary>${states}</details>`
            : "—"}</td>
    </tr>`;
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

function openPlanDialog(planId = null) {
    if (!requirePlanManager()) return;

    editingPlanId = planId;
    planForm.reset();
    const plan = planId ? planRecords.find(item => item.id === planId) : null;
    if (plan) {
        planForm.elements.name.value = plan.name;
        planForm.elements.description.value = plan.description || "";
        planForm.elements.billingInterval.value = plan.billingInterval;
        planForm.elements.intervalCount.value = plan.intervalCount;
    }
    document.getElementById("planDialogTitle").textContent = plan ? "Edit plan" : "Create plan";
    document.getElementById("savePlan").textContent = plan ? "Save changes" : "Create plan";
    document.getElementById("planMessage").textContent = "";
    document.getElementById("planMessage").className = "form-message";
    planDialog.showModal();
}

function openPriceDialog(planId) {
    if (!requirePlanManager()) return;
    selectedPlanId = planId;
    priceForm.reset();
    const plan = planRecords.find(item => item.id === planId);
    const latestPrice = plan?.prices?.[0];
    const now = new Date();
    const latestPriceStart = latestPrice ? new Date(latestPrice.effectiveFrom) : null;
    const defaultStart = latestPriceStart && latestPriceStart >= now
        ? new Date(latestPriceStart.getTime() + 60000)
        : now;
    priceForm.elements.currency.value = latestPrice?.currency || "USD";
    priceForm.elements.effectiveFrom.value = localDateTimeValue(defaultStart);
    document.getElementById("priceMessage").textContent = "";
    document.getElementById("priceMessage").className = "form-message";
    priceDialog.showModal();
}

function localDateTimeValue(date) {
    return new Date(date.getTime() - date.getTimezoneOffset() * 60000)
        .toISOString()
        .slice(0, 16);
}

function requirePlanManager() {
    if (!currentSessionUser) {
        openSignIn();
        return false;
    }
    if (currentSessionUser.user_role !== "TENANT_MANAGER") {
        window.alert("Only team managers can create or change plans and prices.");
        return false;
    }
    return true;
}

function requireCustomerManager() {
    if (!currentSessionUser) {
        openSignIn();
        return false;
    }
    if (currentSessionUser.user_role !== "TENANT_MANAGER") {
        window.alert("Only team managers can create, edit, or archive customers.");
        return false;
    }
    return true;
}

function requireSubscriptionManager() {
    if (!currentSessionUser) {
        openSignIn();
        return false;
    }
    if (currentSessionUser.user_role !== "TENANT_MANAGER") {
        window.alert("Only team managers can create or change subscriptions.");
        return false;
    }
    return true;
}

function activePriceAt(plan, atValue) {
    const at = atValue instanceof Date ? atValue.getTime() : Date.parse(atValue);
    const latestPrice = (plan?.prices || [])
        .filter(price => Date.parse(price.effectiveFrom) <= at)
        .sort((left, right) =>
            Date.parse(right.effectiveFrom) - Date.parse(left.effectiveFrom))[0];
    if (!latestPrice || (latestPrice.effectiveUntil
            && Date.parse(latestPrice.effectiveUntil) <= at)) {
        return null;
    }
    return latestPrice;
}

function openSubscriptionDialog() {
    if (!requireSubscriptionManager()) return;

    subscriptionForm.reset();
    const customerSelect = subscriptionForm.elements.customerId;
    const activeCustomers = customerRecords.filter(customer => customer.status === "ACTIVE");
    customerSelect.innerHTML = activeCustomers.length
        ? activeCustomers.map(customer => `<option value="${escapeHtml(customer.id)}">${escapeHtml(`${customer.firstName} ${customer.lastName}`)} · ${escapeHtml(customer.email)}</option>`).join("")
        : `<option value="">No active customers</option>`;

    const now = new Date();
    const availablePlans = planRecords.filter(plan =>
        plan.active && activePriceAt(plan, now));
    const planSelect = subscriptionForm.elements.planId;
    planSelect.innerHTML = availablePlans.length
        ? availablePlans.map(plan => `<option value="${escapeHtml(plan.id)}">${escapeHtml(plan.name)}</option>`).join("")
        : `<option value="">No active plans with current prices</option>`;
    updateSubscriptionCreatePrices();

    const message = document.getElementById("subscriptionMessage");
    message.textContent = activeCustomers.length && availablePlans.length
        ? "New subscriptions start as pending until their first payment is confirmed."
        : "Add an active customer and a plan with a currently effective price first.";
    message.className = "form-message";
    subscriptionDialog.showModal();
}

function updateSubscriptionCreatePrices() {
    const plan = planRecords.find(item => item.id === subscriptionForm.elements.planId.value);
    const price = activePriceAt(plan, new Date());
    const priceSelect = subscriptionForm.elements.planPriceId;
    priceSelect.innerHTML = price
        ? `<option value="${escapeHtml(price.id)}">${escapeHtml(formatPlanPrice(price))} · effective ${escapeHtml(formatPlanDate(price.effectiveFrom))}</option>`
        : `<option value="">No price effective now</option>`;
}

function openSubscriptionPriceDialog(subscriptionId) {
    if (!requireSubscriptionManager()) return;
    const subscription = subscriptionRecords.find(item => item.id === subscriptionId);
    if (!subscription) return;
    const plan = planRecords.find(item => item.id === subscription.planId);
    const price = activePriceAt(plan, subscription.currentPeriodEnd);
    selectedSubscriptionId = subscriptionId;
    priceChangeForm.reset();
    const priceSelect = priceChangeForm.elements.planPriceId;
    priceSelect.innerHTML = price
        ? `<option value="${escapeHtml(price.id)}">${escapeHtml(formatPlanPrice(price))} · effective ${escapeHtml(formatPlanDate(price.effectiveFrom))}</option>`
        : `<option value="">No price is effective at the next billing date</option>`;
    document.getElementById("priceChangeEffectiveAt").textContent =
        `Any selected price will take effect at ${formatPlanDate(subscription.currentPeriodEnd)}.`;
    const message = document.getElementById("priceChangeMessage");
    message.textContent = price
        ? "Price changes apply next period; the current period keeps its existing price."
        : "Add a plan price effective at the next billing date before scheduling a change.";
    message.className = "form-message";
    document.getElementById("saveSubscriptionPrice").disabled = !price;
    priceChangeDialog.showModal();
}

function openCustomerDialog(customerId = null) {
    if (!requireCustomerManager()) return;

    editingCustomerId = customerId;
    customerForm.reset();
    const customer = customerId
        ? customerRecords.find(item => item.id === customerId)
        : null;
    if (customer) {
        customerForm.elements.firstName.value = customer.firstName;
        customerForm.elements.lastName.value = customer.lastName;
        customerForm.elements.email.value = customer.email;
        customerForm.elements.phone.value = customer.phone || "";
        customerForm.elements.companyName.value = customer.companyName || "";
    }
    document.getElementById("customerDialogTitle").textContent =
        customer ? "Edit customer" : "Add customer";
    document.getElementById("saveCustomer").textContent =
        customer ? "Save changes" : "Add customer";
    const message = document.getElementById("customerMessage");
    message.textContent = "";
    message.className = "form-message";
    customerDialog.showModal();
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
    renderNavigation();
    if (user?.user_role === "TENANT_ACCOUNTANT") {
        renderPage("invoices");
    } else if (!user && activePage === "invoices") {
        invoiceRecords = [];
        renderPage("overview");
    }
    if (activePage === "audit-logs") {
        if (user?.user_role !== "TENANT_MANAGER") {
            renderPage("overview");
        } else {
            void loadAuditLogs();
        }
    }
    if (activePage === "customers") void loadCustomers();
    if (activePage === "plans") void loadPlans();
    if (activePage === "subscriptions") void loadSubscriptions();
    if (activePage === "integrations") void loadStripeStatus();
}

async function restoreSession() {
    try {
        let response = await fetch("/api/auth/me");
        if (response.status === 401) {
            const refreshResponse = await fetch("/api/auth/refresh", { method: "POST" });
            if (refreshResponse.ok) response = await fetch("/api/auth/me");
        }
        if (response.ok) updateSessionUI(await response.json());
        await handleStripeReturn();
    } catch (error) {
        console.error("Could not restore the authentication session.", error);
    }
}

async function loadStripeStatus() {
    const status = document.getElementById("stripeAccountStatus");
    const message = document.getElementById("stripeConnectionMessage");
    const button = content.querySelector("[data-connect-stripe]");
    if (!status || !button) return;
    if (!currentSessionUser) {
        status.textContent = "Sign in to view your Stripe connection.";
        button.hidden = true;
        return;
    }

    button.hidden = currentSessionUser.user_role !== "TENANT_ADMIN";
    message.textContent = "";
    try {
        const response = await fetch("/api/stripe/connect/status");
        if (!response.ok) {
            throw new Error(await apiErrorMessage(response, "Could not load Stripe status."));
        }
        const account = await response.json();
        if (account.onboardingStatus === "COMPLETE" && account.chargesEnabled) {
            status.textContent = "Connected — payments enabled";
            button.hidden = true;
        } else if (account.stripeAccountId) {
            status.textContent = account.requirementsStatus === "ACTION_REQUIRED"
                ? "More information required"
                : "Onboarding incomplete";
            button.textContent = "Continue Stripe onboarding";
        } else {
            status.textContent = "Not connected";
            button.textContent = "Connect Stripe";
        }
    } catch (error) {
        status.textContent = "Could not load connection status.";
        message.textContent = error.message;
        message.className = "form-message error";
    }
}

async function connectStripe(button) {
    if (!currentSessionUser) {
        openSignIn();
        return;
    }
    if (currentSessionUser.user_role !== "TENANT_ADMIN") {
        window.alert("Only tenant admins can connect Stripe.");
        return;
    }

    const message = document.getElementById("stripeConnectionMessage");
    button.disabled = true;
    message.textContent = "Preparing Stripe onboarding…";
    message.className = "form-message";
    try {
        const response = await fetchWithCsrf("/api/stripe/connect/onboarding", {
            method: "POST"
        });
        if (!response.ok) {
            throw new Error(await apiErrorMessage(response, "Could not start Stripe onboarding."));
        }
        const result = await response.json();
        if (!result.url) throw new Error("Stripe did not return an onboarding link.");
        window.location.assign(result.url);
    } catch (error) {
        message.textContent = error.message;
        message.className = "form-message error";
        button.disabled = false;
    }
}

async function handleStripeReturn() {
    const query = new URLSearchParams(window.location.search);
    const stripeReturn = query.get("stripe");
    if (stripeReturn !== "complete" && stripeReturn !== "refresh") return;

    renderPage("integrations");
    if (!currentSessionUser) {
        document.getElementById("stripeConnectionMessage").textContent =
            "Sign in to refresh your Stripe connection status.";
        openSignIn();
        return;
    }

    query.delete("stripe");
    const queryString = query.toString();
    window.history.replaceState(
        null,
        "",
        `${window.location.pathname}${queryString ? `?${queryString}` : ""}`);
    const message = document.getElementById("stripeConnectionMessage");
    try {
        const response = await fetchWithCsrf("/api/stripe/connect/synchronize", {
            method: "POST"
        });
        if (!response.ok) {
            throw new Error(await apiErrorMessage(response, "Could not refresh Stripe status."));
        }
        const account = await response.json();
        await loadStripeStatus();
        message.textContent = account.onboardingStatus === "COMPLETE"
            ? "Stripe is connected and ready to accept payments."
            : "Stripe onboarding is not complete yet. Continue onboarding to provide the remaining information.";
        message.className = account.onboardingStatus === "COMPLETE"
            ? "form-message success"
            : "form-message";
    } catch (error) {
        message.textContent = error.message;
        message.className = "form-message error";
    }
}

async function signOut() {
    const response = await fetch("/api/auth/logout", { method: "POST" });
    if (!response.ok) throw new Error("Sign out failed.");
    updateSessionUI(null);
}

async function deactivatePlan(planId) {
    if (!requirePlanManager()) return;
    const plan = planRecords.find(item => item.id === planId);
    if (!plan || !window.confirm(`Deactivate "${plan.name}"? Existing subscriptions will be unchanged.`)) {
        return;
    }
    try {
        const response = await fetchWithCsrf(`/api/plans/${encodeURIComponent(planId)}/deactivate`, {
            method: "PATCH"
        });
        if (!response.ok) {
            throw new Error(await apiErrorMessage(response, "Could not deactivate the plan."));
        }
        await loadPlans();
    } catch (error) {
        window.alert(error.message);
    }
}

async function archiveCustomer(customerId) {
    if (!requireCustomerManager()) return;
    const customer = customerRecords.find(item => item.id === customerId);
    if (!customer || !window.confirm(
        `Archive "${customer.firstName} ${customer.lastName}"? Their billing history will be preserved.`)) {
        return;
    }
    try {
        const response = await fetchWithCsrf(
            `/api/customers/${encodeURIComponent(customerId)}/archive`,
            { method: "PATCH" });
        if (!response.ok) {
            throw new Error(await apiErrorMessage(response, "Could not archive the customer."));
        }
        await loadCustomers();
    } catch (error) {
        window.alert(error.message);
    }
}

async function setSubscriptionCancellation(subscriptionId, enabled) {
    if (!requireSubscriptionManager()) return;
    const subscription = subscriptionRecords.find(item => item.id === subscriptionId);
    if (!subscription) return;
    if (enabled && !window.confirm(
        `Cancel ${subscription.customerName}'s subscription at the end of the current billing period?`)) {
        return;
    }
    try {
        const response = await fetchWithCsrf(
            `/api/subscriptions/${encodeURIComponent(subscriptionId)}/cancel-at-period-end`,
            {
                method: "PATCH",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify({ enabled })
            });
        if (!response.ok) {
            throw new Error(await apiErrorMessage(response, "Could not update cancellation settings."));
        }
        await loadSubscriptions();
    } catch (error) {
        window.alert(error.message);
    }
}

async function cancelSubscriptionImmediately(subscriptionId) {
    if (!requireSubscriptionManager()) return;
    const subscription = subscriptionRecords.find(item => item.id === subscriptionId);
    if (!subscription || !window.confirm(
        `Cancel ${subscription.customerName}'s subscription immediately? This cannot be undone.`)) {
        return;
    }
    try {
        const response = await fetchWithCsrf(
            `/api/subscriptions/${encodeURIComponent(subscriptionId)}/cancel`,
            { method: "POST" });
        if (!response.ok) {
            throw new Error(await apiErrorMessage(response, "Could not cancel the subscription."));
        }
        await loadSubscriptions();
    } catch (error) {
        window.alert(error.message);
    }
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
    if (event.target.closest("[data-open-audit-logs]")) {
        if (currentSessionUser?.user_role !== "TENANT_MANAGER") {
            window.alert("Only tenant managers can view audit logs.");
            return;
        }
        auditLogPage = 0;
        renderPage("audit-logs");
        return;
    }
    if (event.target.closest("[data-refresh-audit-logs]")) {
        void loadAuditLogs();
        return;
    }
    if (event.target.closest("[data-audit-previous]")) {
        if (auditLogPage > 0) {
            auditLogPage -= 1;
            void loadAuditLogs();
        }
        return;
    }
    if (event.target.closest("[data-audit-next]")) {
        auditLogPage += 1;
        void loadAuditLogs();
        return;
    }
    const connectStripeButton = event.target.closest("[data-connect-stripe]");
    if (connectStripeButton) {
        void connectStripe(connectStripeButton);
        return;
    }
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
    if (event.target.closest("[data-create-plan]")) {
        openPlanDialog();
        return;
    }
    if (event.target.closest("[data-create-customer]")) {
        openCustomerDialog();
        return;
    }
    if (event.target.closest("[data-create-subscription]")) {
        openSubscriptionDialog();
        return;
    }
    if (event.target.closest("[data-refresh-subscriptions]")) {
        void loadSubscriptions();
        return;
    }
    const changeSubscriptionPriceButton = event.target.closest("[data-change-subscription-price]");
    if (changeSubscriptionPriceButton) {
        openSubscriptionPriceDialog(changeSubscriptionPriceButton.dataset.changeSubscriptionPrice);
        return;
    }
    const cancellationButton = event.target.closest("[data-toggle-subscription-cancel]");
    if (cancellationButton) {
        void setSubscriptionCancellation(
            cancellationButton.dataset.subscriptionId,
            cancellationButton.dataset.toggleSubscriptionCancel === "true");
        return;
    }
    const cancelSubscriptionButton = event.target.closest("[data-cancel-subscription]");
    if (cancelSubscriptionButton) {
        void cancelSubscriptionImmediately(cancelSubscriptionButton.dataset.cancelSubscription);
        return;
    }
    const editCustomerButton = event.target.closest("[data-edit-customer]");
    if (editCustomerButton) {
        openCustomerDialog(editCustomerButton.dataset.editCustomer);
        return;
    }
    const archiveCustomerButton = event.target.closest("[data-archive-customer]");
    if (archiveCustomerButton) {
        void archiveCustomer(archiveCustomerButton.dataset.archiveCustomer);
        return;
    }
    if (event.target.closest("[data-refresh-customers]")) {
        void loadCustomers();
        return;
    }
    const editPlanButton = event.target.closest("[data-edit-plan]");
    if (editPlanButton) {
        openPlanDialog(editPlanButton.dataset.editPlan);
        return;
    }
    const addPriceButton = event.target.closest("[data-add-plan-price]");
    if (addPriceButton) {
        openPriceDialog(addPriceButton.dataset.addPlanPrice);
        return;
    }
    const deactivateButton = event.target.closest("[data-deactivate-plan]");
    if (deactivateButton) {
        void deactivatePlan(deactivateButton.dataset.deactivatePlan);
        return;
    }
    if (event.target.closest("[data-refresh-plans]")) {
        void loadPlans();
        return;
    }
    if (event.target.closest("[data-refresh-invoices]")) {
        void loadInvoices();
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
document.getElementById("cancelCustomer").addEventListener("click", () => customerDialog.close());
document.getElementById("cancelSubscription").addEventListener("click", () => subscriptionDialog.close());
document.getElementById("cancelSubscriptionPrice").addEventListener("click", () => priceChangeDialog.close());
document.getElementById("cancelPlan").addEventListener("click", () => planDialog.close());
document.getElementById("cancelPrice").addEventListener("click", () => priceDialog.close());
subscriptionForm.elements.planId.addEventListener("change", updateSubscriptionCreatePrices);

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
        await handleStripeReturn();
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

document.getElementById("openPasswordResetRequest").addEventListener("click", () => {
    passwordResetRequestForm.reset();
    passwordResetRequestForm.elements.tenantSlug.value =
        signInForm.elements.tenantSlug.value.trim();
    passwordResetRequestForm.elements.email.value = signInForm.elements.email.value.trim();
    const message = document.getElementById("passwordResetRequestMessage");
    message.textContent = "";
    message.className = "form-message";
    signInDialog.close();
    passwordResetRequestDialog.showModal();
});

document.getElementById("returnToSignIn").addEventListener("click", () => {
    passwordResetRequestDialog.close();
    signInDialog.showModal();
});

document.getElementById("restartPasswordReset").addEventListener("click", () => {
    passwordResetDialog.close();
    passwordResetRequestDialog.showModal();
});

passwordResetRequestForm.addEventListener("submit", async event => {
    event.preventDefault();
    const submit = document.getElementById("passwordResetRequestSubmit");
    const message = document.getElementById("passwordResetRequestMessage");
    const formData = new FormData(passwordResetRequestForm);
    submit.disabled = true;
    submit.textContent = "Sending…";
    message.textContent = "";
    message.className = "form-message";

    try {
        const response = await fetchWithCsrf("/api/auth/password-reset/request", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({
                tenantSlug: formData.get("tenantSlug"),
                email: formData.get("email")
            })
        });
        const result = await response.json();
        if (!response.ok) throw new Error(result.message || "Could not request a reset link.");
        message.textContent = result.message;
        message.className = "form-message success";
    } catch (error) {
        message.textContent = error instanceof TypeError
            ? "Could not reach the password reset service. Check that the application is running."
            : error.message;
        message.className = "form-message error";
    } finally {
        submit.disabled = false;
        submit.textContent = "Send reset link";
    }
});

passwordResetForm.addEventListener("submit", async event => {
    event.preventDefault();
    const message = document.getElementById("passwordResetMessage");
    if (!passwordResetToken) {
        message.textContent = "This reset link is invalid or expired. Request another link.";
        message.className = "form-message error";
        return;
    }

    const formData = new FormData(passwordResetForm);
    const newPassword = formData.get("newPassword");
    if (newPassword !== formData.get("confirmPassword")) {
        message.textContent = "The passwords do not match.";
        message.className = "form-message error";
        return;
    }

    const submit = document.getElementById("passwordResetSubmit");
    submit.disabled = true;
    submit.textContent = "Saving…";
    message.textContent = "";
    message.className = "form-message";
    try {
        const response = await fetchWithCsrf("/api/auth/password-reset/complete", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ token: passwordResetToken, newPassword })
        });
        if (!response.ok) {
            const result = await response.json().catch(() => ({}));
            throw new Error(result.message || "Could not reset the password.");
        }

        passwordResetToken = null;
        passwordResetForm.reset();
        window.history.replaceState(
            null,
            "",
            `${window.location.pathname}${window.location.search}`);
        message.textContent = "Your password was reset. Sign in with your new password.";
        message.className = "form-message success";
        window.setTimeout(() => {
            passwordResetDialog.close();
            signInDialog.showModal();
        }, 900);
    } catch (error) {
        message.textContent = error instanceof TypeError
            ? "Could not reach the password reset service. Check that the application is running."
            : error.message;
        message.className = "form-message error";
    } finally {
        submit.disabled = false;
        submit.textContent = "Save new password";
    }
});

planForm.addEventListener("submit", async event => {
    event.preventDefault();
    if (!requirePlanManager()) return;
    const submit = document.getElementById("savePlan");
    const formData = new FormData(planForm);
    const request = {
        name: formData.get("name"),
        description: formData.get("description"),
        billingInterval: formData.get("billingInterval"),
        intervalCount: Number(formData.get("intervalCount"))
    };

    submit.disabled = true;
    submit.textContent = "Saving plan…";
    const message = document.getElementById("planMessage");
    message.textContent = "";
    message.className = "form-message";

    try {
        const response = await fetchWithCsrf(
            editingPlanId ? `/api/plans/${encodeURIComponent(editingPlanId)}` : "/api/plans",
            {
                method: editingPlanId ? "PUT" : "POST",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify(request)
            });
        if (!response.ok) {
            throw new Error(await apiErrorMessage(response, "Could not save the plan."));
        }
        planDialog.close();
        await loadPlans();
    } catch (error) {
        message.textContent = error.message;
        message.className = "form-message error";
    } finally {
        submit.disabled = false;
        submit.textContent = editingPlanId ? "Save changes" : "Create plan";
    }
});

priceForm.addEventListener("submit", async event => {
    event.preventDefault();
    if (!requirePlanManager()) return;
    const submit = document.getElementById("savePrice");
    const formData = new FormData(priceForm);
    const effectiveUntil = formData.get("effectiveUntil");
    const request = {
        amount: formData.get("amount"),
        currency: formData.get("currency"),
        effectiveFrom: new Date(formData.get("effectiveFrom")).toISOString(),
        effectiveUntil: effectiveUntil ? new Date(effectiveUntil).toISOString() : null
    };

    submit.disabled = true;
    submit.textContent = "Adding price…";
    const message = document.getElementById("priceMessage");
    message.textContent = "";
    message.className = "form-message";

    try {
        const response = await fetchWithCsrf(
            `/api/plans/${encodeURIComponent(selectedPlanId)}/prices`,
            {
                method: "POST",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify(request)
            });
        if (!response.ok) {
            throw new Error(await apiErrorMessage(response, "Could not add the price."));
        }
        priceDialog.close();
        await loadPlans();
    } catch (error) {
        message.textContent = error.message;
        message.className = "form-message error";
    } finally {
        submit.disabled = false;
        submit.textContent = "Add price";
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

customerForm.addEventListener("submit", async event => {
    event.preventDefault();
    if (!requireCustomerManager()) return;

    const submit = document.getElementById("saveCustomer");
    const formData = new FormData(customerForm);
    const request = {
        firstName: formData.get("firstName"),
        lastName: formData.get("lastName"),
        email: formData.get("email"),
        phone: formData.get("phone"),
        companyName: formData.get("companyName")
    };
    const message = document.getElementById("customerMessage");
    submit.disabled = true;
    submit.textContent = "Saving customer…";
    message.textContent = "";
    message.className = "form-message";

    try {
        const response = await fetchWithCsrf(
            editingCustomerId
                ? `/api/customers/${encodeURIComponent(editingCustomerId)}`
                : "/api/customers",
            {
                method: editingCustomerId ? "PUT" : "POST",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify(request)
            });
        if (!response.ok) {
            throw new Error(await apiErrorMessage(response, "Could not save the customer."));
        }
        customerDialog.close();
        await loadCustomers();
    } catch (error) {
        message.textContent = error.message;
        message.className = "form-message error";
    } finally {
        submit.disabled = false;
        submit.textContent = editingCustomerId ? "Save changes" : "Add customer";
    }
});

subscriptionForm.addEventListener("submit", async event => {
    event.preventDefault();
    if (!requireSubscriptionManager()) return;

    const submit = document.getElementById("saveSubscription");
    const request = {
        customerId: subscriptionForm.elements.customerId.value,
        planId: subscriptionForm.elements.planId.value,
        planPriceId: subscriptionForm.elements.planPriceId.value
    };
    const message = document.getElementById("subscriptionMessage");
    submit.disabled = true;
    submit.textContent = "Creating subscription…";
    message.textContent = "";
    message.className = "form-message";

    try {
        const response = await fetchWithCsrf("/api/subscriptions", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify(request)
        });
        if (!response.ok) {
            throw new Error(await apiErrorMessage(response, "Could not create the subscription."));
        }
        subscriptionDialog.close();
        await loadSubscriptions();
    } catch (error) {
        message.textContent = error.message;
        message.className = "form-message error";
    } finally {
        submit.disabled = false;
        submit.textContent = "Create subscription";
    }
});

priceChangeForm.addEventListener("submit", async event => {
    event.preventDefault();
    if (!requireSubscriptionManager()) return;

    const submit = document.getElementById("saveSubscriptionPrice");
    const message = document.getElementById("priceChangeMessage");
    submit.disabled = true;
    submit.textContent = "Scheduling change…";
    message.className = "form-message";
    try {
        const response = await fetchWithCsrf(
            `/api/subscriptions/${encodeURIComponent(selectedSubscriptionId)}/price`,
            {
                method: "PATCH",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify({ planPriceId: priceChangeForm.elements.planPriceId.value })
            });
        if (!response.ok) {
            throw new Error(await apiErrorMessage(response, "Could not schedule the price change."));
        }
        priceChangeDialog.close();
        await loadSubscriptions();
    } catch (error) {
        message.textContent = error.message;
        message.className = "form-message error";
    } finally {
        submit.disabled = false;
        submit.textContent = "Schedule change";
    }
});

renderPage("overview");
const passwordResetHash = window.location.hash;
if (passwordResetHash.startsWith("#password-reset")) {
    const query = passwordResetHash.split("?", 2)[1] || "";
    passwordResetToken = new URLSearchParams(query).get("token");
    passwordResetDialog.showModal();
    if (!passwordResetToken) {
        const message = document.getElementById("passwordResetMessage");
        message.textContent = "This reset link is invalid or expired. Request another link.";
        message.className = "form-message error";
    }
}
restoreSession();
