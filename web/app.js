(() => {
  "use strict";

  const loginView = document.querySelector("#login-view");
  const appView = document.querySelector("#app-view");
  const message = document.querySelector("#login-message");
  const toast = document.querySelector("#toast");
  const apiBase = new URL("/api/", window.location.href);
  let currentUser = null;
  let inventory = [];
  let selectedItemId = null;
  let selectedUserId = null;
  let userRoleFilter = "ALL";
  let toastTimer;
  let refreshTimer;
  let greetingTimer;

  const roleNames = {
    ADMIN_TU: "Admin TU",
    DOSEN: "Dosen",
    MAHASISWA: "Mahasiswa"
  };

  async function api(path, method = "GET", data = null) {
    const options = { method, credentials: "same-origin", headers: {} };
    if (data) {
      options.headers["Content-Type"] = "application/x-www-form-urlencoded;charset=UTF-8";
      options.body = new URLSearchParams(data).toString();
    }
    if (currentUser && ["POST", "PUT", "DELETE"].includes(method)) {
      options.headers["X-CSRF-TOKEN"] = currentUser.csrfToken;
    }
    const response = await fetch(new URL(path, apiBase), options);
    const result = await response.json();
    if (!response.ok) {
      if (response.status === 401 && currentUser) showLogin();
      throw new Error(result.error || "Permintaan gagal.");
    }
    return result;
  }

  function showToast(text, isError = false) {
    toast.textContent = text;
    toast.classList.toggle("error", isError);
    toast.classList.add("show");
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => toast.classList.remove("show"), 3200);
  }

  function showLogin() {
    clearInterval(refreshTimer);
    clearInterval(greetingTimer);
    refreshTimer = null;
    greetingTimer = null;
    currentUser = null;
    appView.hidden = true;
    loginView.hidden = false;
    message.textContent = "";
    document.querySelector("#login-form").reset();
    api("setup").then(result => {
      document.querySelector("#login-panel").hidden = result.available;
      document.querySelector("#setup-panel").hidden = !result.available;
    }).catch(error => { message.textContent = error.message; });
  }

  function formValues(form) {
    return Object.fromEntries(new FormData(form).entries());
  }

  function switchToDashboard(user) {
    currentUser = user;
    loginView.hidden = true;
    appView.hidden = false;
    document.querySelectorAll(".tab").forEach((tab, index) =>
      tab.classList.toggle("active", index === 0));
    document.querySelectorAll(".content-panel").forEach(panel => {
      panel.hidden = panel.id !== "inventory-panel";
    });
    const admin = user.role === "ADMIN_TU";
    document.querySelector("#user-label").textContent =
      `${user.name} (${roleNames[user.role] || user.role})`;
    document.querySelector("#dashboard-title").textContent = user.name;
    document.querySelector("#dashboard-role").textContent =
      `Dashboard ${roleNames[user.role] || user.role}`;
    document.querySelector("#dashboard-description").textContent =
      "Selamat datang kembali di Sistem Informasi Inventaris Ruang 309. "
        + "Semoga aktivitas hari ini berjalan lancar dan menyenangkan.";
    document.querySelectorAll(".admin-only").forEach(element => {
      element.hidden = !admin;
    });
    userRoleFilter = "ALL";
    setUserRoleFields();
    document.querySelector("#loan-heading").textContent = admin
      ? "Kelola Pengajuan dan Pengembalian" : "Status dan Riwayat Peminjaman";
    document.querySelector("#loan-form").hidden = false;
    updateDashboardGreeting();
    clearInterval(greetingTimer);
    greetingTimer = setInterval(updateDashboardGreeting, 30000);
    loadDashboard().catch(error => showToast(error.message, true));
    clearInterval(refreshTimer);
    refreshTimer = setInterval(() => {
      if (document.hidden || !currentUser) return;
      Promise.all([loadInventory(), loadLoans(), loadDamage()])
        .catch(error => showToast(error.message, true));
      if (currentUser.role === "ADMIN_TU" && !document.querySelector("#reports-panel").hidden) {
        loadReports().catch(error => showToast(error.message, true));
      }
    }, 15000);
  }

  function updateDashboardGreeting() {
    const hour = new Date().getHours();
    const greeting = hour >= 4 && hour < 11 ? "Selamat Pagi ☀️"
      : hour >= 11 && hour < 15 ? "Selamat Siang 🌤️"
      : hour >= 15 && hour < 18 ? "Selamat Sore 🌇"
      : "Selamat Malam 🌙";
    document.querySelector("#dashboard-greeting").textContent = greeting;
  }

  async function loadDashboard() {
    await Promise.all([loadInventory(), loadLoans(), loadDamage(), loadProfile()]);
    if (currentUser.role === "ADMIN_TU") {
      await Promise.all([loadUsers(), loadReports()]);
    }
  }

  async function loadProfile() {
    const user = await api("me");
    currentUser = { ...currentUser, ...user };
    const form = document.querySelector("#profile-form");
    form.elements.username.value = user.username;
    form.elements.name.value = user.name;
    form.elements.nidn.value = user.nidn || "";
    form.elements.nim.value = user.nim || "";
    form.elements.programStudi.value = user.programStudi || "";
    form.elements.fakultas.value = user.fakultas || "";
    form.elements.angkatan.value = user.angkatan || "";
    form.elements.password.value = "";
    document.querySelectorAll(".profile-role-fields").forEach(field => {
      const visible = field.dataset.role.split(" ").includes(user.role);
      field.hidden = !visible;
      field.querySelector("input").required = visible;
    });
    document.querySelector("#user-label").textContent =
      `${user.name} (${roleNames[user.role] || user.role})`;
    document.querySelector("#dashboard-title").textContent = user.name;
    document.querySelector("#dashboard-role").textContent =
      `Dashboard ${roleNames[user.role] || user.role}`;
  }

  async function loadInventory(filter = "") {
    inventory = await api(`inventory?q=${encodeURIComponent(filter)}`);
    const body = document.querySelector("#inventory-rows");
    body.replaceChildren();
    inventory.forEach(item => {
      const row = document.createElement("tr");
      row.dataset.id = item.id;
      [item.code, item.name, item.category, item.quantity, item.condition,
        item.location, item.available].forEach(value => appendCell(row, value));
      if (currentUser.role === "ADMIN_TU") {
        row.tabIndex = 0;
        row.addEventListener("click", () => selectInventory(item, row));
      }
      body.append(row);
    });
    fillItemOptions("#loan-item", inventory.filter(item => item.available > 0));
    fillItemOptions("#damage-item", inventory);
  }

  function selectInventory(item, row) {
    document.querySelectorAll("#inventory-rows tr").forEach(el => el.classList.remove("selected"));
    row.classList.add("selected");
    selectedItemId = item.id;
    const form = document.querySelector("#inventory-form");
    form.elements.code.value = item.code;
    form.elements.name.value = item.name;
    form.elements.category.value = item.category;
    form.elements.quantity.value = item.quantity;
    form.elements.condition.value = item.condition;
    form.elements.location.value = item.location;
    document.querySelector("#inventory-update").disabled = false;
    document.querySelector("#inventory-delete").disabled = false;
  }

  function fillItemOptions(selector, items) {
    const select = document.querySelector(selector);
    const previous = select.value;
    select.replaceChildren();
    if (!items.length) {
      const option = document.createElement("option");
      option.value = "";
      option.textContent = "Tidak ada barang tersedia";
      select.append(option);
      return;
    }
    items.forEach(item => {
      const option = document.createElement("option");
      option.value = item.id;
      option.textContent = `${item.name} — tersedia ${item.available}`;
      select.append(option);
    });
    if (items.some(item => String(item.id) === previous)) select.value = previous;
  }

  async function loadLoans() {
    const loans = await api("loans");
    const body = document.querySelector("#loan-rows");
    body.replaceChildren();
    loans.forEach(loan => {
      const row = document.createElement("tr");
      appendCell(row, loan.applicant);
      appendCell(row, roleNames[loan.role] || loan.role);
      appendCell(row, loan.item || "—");
      appendCell(row, loan.quantity);
      appendCell(row, loan.submitted);
      const status = document.createElement("span");
      status.className = "status";
      status.dataset.status = loan.status;
      status.textContent = loan.status;
      const statusCell = document.createElement("td");
      statusCell.append(status);
      row.append(statusCell);
      appendCell(row, loan.returnStatus);
      appendCell(row, loan.notes || "—");
      appendCell(row, loan.approvedBy || "—");
      appendCell(row, loan.returnedBy || "—");
      const actions = document.createElement("td");
      const group = document.createElement("div");
      group.className = "row-actions";
      if (currentUser.role === "ADMIN_TU") {
        if (loan.status === "Menunggu") {
          group.append(actionButton("Setujui", "secondary", () => mutateLoan(loan.id, "approve")));
          group.append(actionButton("Tolak", "danger", () => mutateLoan(loan.id, "reject")));
        }
        if (loan.status === "Disetujui" && loan.returnStatus === "Menunggu") {
          group.append(actionButton("Setujui Kembali", "primary",
            () => processReturnRequest(loan.id, "approve")));
          group.append(actionButton("Tolak Kembali", "danger",
            () => processReturnRequest(loan.id, "reject")));
        } else if (loan.status === "Disetujui") {
          group.append(actionButton("Catat Pengembalian", "primary",
            () => returnLoan(loan.id)));
        }
      } else if (loan.status === "Disetujui"
          && loan.returnStatus !== "Menunggu" && loan.returnStatus !== "Selesai") {
        group.append(actionButton("Ajukan Pengembalian", "secondary",
          () => requestReturn(loan.id)));
      }
      actions.append(group);
      row.append(actions);
      body.append(row);
    });
  }

  async function requestReturn(id) {
    try {
      await api(`loans/${id}/return-request`, "POST", {});
      showToast("Pengajuan pengembalian berhasil dikirim.");
      await loadLoans();
    } catch (error) { showToast(error.message, true); }
  }

  async function processReturnRequest(id, action) {
    let condition = "Baik";
    if (action === "approve") {
      const dialog = document.querySelector("#return-dialog");
      const closed = new Promise(resolve =>
        dialog.addEventListener("close", resolve, { once: true }));
      dialog.showModal();
      await closed;
      if (dialog.returnValue !== "save") return;
      condition = document.querySelector("#return-condition").value;
    }
    try {
      await api(`loans/${id}/return-request/${action}`, "POST", { condition });
      showToast(action === "approve"
        ? "Pengajuan pengembalian disetujui." : "Pengajuan pengembalian ditolak.");
      await Promise.all([loadLoans(), loadInventory()]);
    } catch (error) { showToast(error.message, true); }
  }

  async function mutateLoan(id, action) {
    try {
      await api(`loans/${id}/${action}`, "POST", {});
      showToast(action === "approve" ? "Peminjaman disetujui." : "Peminjaman ditolak.");
      await Promise.all([loadLoans(), loadInventory()]);
      if (currentUser.role === "ADMIN_TU") await loadReports();
    } catch (error) { showToast(error.message, true); }
  }

  async function returnLoan(id) {
    const dialog = document.querySelector("#return-dialog");
    const closed = new Promise(resolve => dialog.addEventListener("close", resolve, { once: true }));
    dialog.showModal();
    await closed;
    if (dialog.returnValue !== "save") return;
    const condition = document.querySelector("#return-condition").value;
    try {
      await api(`loans/${id}/return`, "POST", { condition: condition.trim() });
      showToast("Pengembalian berhasil dicatat.");
      await Promise.all([loadLoans(), loadInventory()]);
      if (currentUser.role === "ADMIN_TU") await loadReports();
    } catch (error) { showToast(error.message, true); }
  }

  async function loadDamage() {
    const reports = await api("damage");
    const body = document.querySelector("#damage-rows");
    body.replaceChildren();
    reports.forEach(report => {
      const row = document.createElement("tr");
      appendCell(row, report.reporter);
      appendCell(row, report.item || "—");
      appendCell(row, report.description);
      appendCell(row, report.date);
      const status = document.createElement("span");
      status.className = "status";
      status.dataset.status = report.status;
      status.textContent = report.status;
      const statusCell = document.createElement("td");
      statusCell.append(status);
      row.append(statusCell);
      if (currentUser.role === "ADMIN_TU") {
        const actions = document.createElement("td");
        const select = document.createElement("select");
        ["Menunggu", "Ditindaklanjuti", "Selesai"].forEach(value => {
          const option = document.createElement("option");
          option.value = value;
          option.textContent = value;
          select.append(option);
        });
        select.value = report.status;
        const button = actionButton("Simpan", "secondary", async () => {
          try {
            await api(`damage/${report.id}`, "PUT", { status: select.value });
            showToast("Status laporan diperbarui.");
            await loadDamage();
          } catch (error) { showToast(error.message, true); }
        });
        actions.append(select, button);
        row.append(actions);
      }
      body.append(row);
    });
  }

  async function loadUsers() {
    const users = await api("users");
    const body = document.querySelector("#user-rows");
    body.replaceChildren();
    selectedUserId = null;
    document.querySelector("#user-update").disabled = true;
    document.querySelector("#user-delete").disabled = true;
    const filter = document.querySelector("#users-search").value.trim().toLowerCase();
    users.filter(user => (userRoleFilter === "ALL" || user.role === userRoleFilter)
      && (!filter || [user.username, user.name, user.nidn, user.nim,
        user.programStudi, user.fakultas, user.angkatan, user.role]
        .some(value => String(value || "").toLowerCase().includes(filter))))
      .forEach(user => {
      const row = document.createElement("tr");
      row.dataset.id = user.id;
      [user.role === "DOSEN" ? user.nidn : user.nim, user.name,
        user.programStudi, user.fakultas, user.angkatan,
        user.username, roleNames[user.role] || user.role]
        .forEach(value => appendCell(row, value));
      row.addEventListener("click", () => selectUser(user, row));
      body.append(row);
    });
  }

  function setUserRoleFields() {
    const form = document.querySelector("#user-form");
    const role = userRoleFilter === "ALL" ? form.elements.role.value : userRoleFilter;
    if (userRoleFilter !== "ALL") form.elements.role.value = userRoleFilter;
    form.elements.role.disabled = userRoleFilter !== "ALL";
    document.querySelectorAll(".role-fields").forEach(field => {
      const visible = field.dataset.role.split(" ").includes(role);
      field.hidden = !visible;
      const input = field.querySelector("input");
      input.required = visible;
      if (!visible) input.value = "";
    });
    const roleName = role === "ALL" ? "Pengguna" : `Data ${roleNames[role]}`;
    document.querySelector("#users-heading").textContent =
      userRoleFilter === "ALL" ? "Manajemen Pengguna" : roleName;
  }

  function selectUser(user, row) {
    document.querySelectorAll("#user-rows tr").forEach(el => el.classList.remove("selected"));
    row.classList.add("selected");
    selectedUserId = user.id;
    const form = document.querySelector("#user-form");
    form.elements.username.value = user.username;
    form.elements.name.value = user.name;
    form.elements.role.value = user.role;
    form.elements.nidn.value = user.nidn || "";
    form.elements.nim.value = user.nim || "";
    form.elements.programStudi.value = user.programStudi || "";
    form.elements.fakultas.value = user.fakultas || "";
    form.elements.angkatan.value = user.angkatan || "";
    form.elements.password.value = "";
    setUserRoleFields();
    document.querySelector("#user-update").disabled = false;
    document.querySelector("#user-delete").disabled = user.id === currentUser.id;
  }

  async function loadReports() {
    const reports = await api("reports");
    const inventoryRows = document.querySelector("#report-inventory");
    inventoryRows.replaceChildren();
    reports.inventory.forEach(item => {
      const row = document.createElement("tr");
      [item.category || "Tanpa kategori", item.types, item.quantity].forEach(value => appendCell(row, value));
      inventoryRows.append(row);
    });
    const loanRows = document.querySelector("#report-loans");
    loanRows.replaceChildren();
    Object.entries(reports.loans).forEach(([status, count]) => {
      const row = document.createElement("tr");
      appendCell(row, status);
      appendCell(row, count);
      loanRows.append(row);
    });
  }

  function appendCell(row, value) {
    const cell = document.createElement("td");
    cell.textContent = value === null || value === undefined ? "" : String(value);
    row.append(cell);
    return cell;
  }

  function actionButton(text, style, action) {
    const button = document.createElement("button");
    button.type = "button";
    button.className = `button ${style}`;
    button.textContent = text;
    button.addEventListener("click", event => {
      event.stopPropagation();
      action();
    });
    return button;
  }

  function resetInventoryForm() {
    document.querySelector("#inventory-form").reset();
    selectedItemId = null;
    document.querySelector("#inventory-update").disabled = true;
    document.querySelector("#inventory-delete").disabled = true;
    document.querySelectorAll("#inventory-rows tr").forEach(el => el.classList.remove("selected"));
  }

  function resetUserForm() {
    document.querySelector("#user-form").reset();
    selectedUserId = null;
    if (userRoleFilter !== "ALL") {
      document.querySelector("#user-form").elements.role.value = userRoleFilter;
    }
    setUserRoleFields();
    document.querySelector("#user-update").disabled = true;
    document.querySelector("#user-delete").disabled = true;
    document.querySelectorAll("#user-rows tr").forEach(el => el.classList.remove("selected"));
  }

  document.querySelector("#login-form").addEventListener("submit", async event => {
    event.preventDefault();
    message.textContent = "";
    try {
      const user = await api("login", "POST", formValues(event.currentTarget));
      switchToDashboard(user);
    } catch (error) { message.textContent = error.message; }
  });

  document.querySelector("#setup-form").addEventListener("submit", async event => {
    event.preventDefault();
    message.textContent = "";
    try {
      const user = await api("setup", "POST", formValues(event.currentTarget));
      switchToDashboard(user);
    } catch (error) { message.textContent = error.message; }
  });

  document.querySelector("#logout-button").addEventListener("click", async () => {
    try { await api("logout", "POST", {}); } catch (error) { showToast(error.message, true); }
    showLogin();
  });

  document.querySelectorAll(".tab").forEach(tab => tab.addEventListener("click", () => {
    document.querySelectorAll(".tab").forEach(item => item.classList.toggle("active", item === tab));
    document.querySelectorAll(".content-panel").forEach(panel => {
      panel.hidden = panel.id !== tab.dataset.panel;
    });
    if (tab.dataset.panel === "users-panel") {
      userRoleFilter = tab.dataset.userRole || "ALL";
      setUserRoleFields();
      if (currentUser && currentUser.role === "ADMIN_TU") {
        loadUsers().catch(error => showToast(error.message, true));
      }
    }
  }));

  document.querySelector("#login-form").elements.username.focus();
  document.querySelector("#inventory-refresh").addEventListener("click", () =>
    loadInventory().catch(error => showToast(error.message, true)));
  document.querySelector("#search-button").addEventListener("click", () =>
    loadInventory(document.querySelector("#inventory-search").value)
      .catch(error => showToast(error.message, true)));
  document.querySelector("#inventory-search").addEventListener("keydown", event => {
    if (event.key === "Enter") {
      event.preventDefault();
      document.querySelector("#search-button").click();
    }
  });
  document.querySelector("#inventory-form").addEventListener("submit", async event => {
    event.preventDefault();
    try {
      await api("inventory", "POST", formValues(event.currentTarget));
      resetInventoryForm();
      showToast("Barang berhasil ditambahkan.");
      await loadInventory();
    } catch (error) { showToast(error.message, true); }
  });
  document.querySelector("#inventory-update").addEventListener("click", async () => {
    if (selectedItemId === null) return;
    try {
      await api(`inventory/${selectedItemId}`, "PUT",
        formValues(document.querySelector("#inventory-form")));
      resetInventoryForm();
      showToast("Barang berhasil diubah.");
      await loadInventory();
    } catch (error) { showToast(error.message, true); }
  });
  document.querySelector("#inventory-delete").addEventListener("click", async () => {
    if (selectedItemId === null || !window.confirm("Hapus barang yang dipilih?")) return;
    try {
      await api(`inventory/${selectedItemId}`, "DELETE");
      resetInventoryForm();
      showToast("Barang berhasil dihapus.");
      await loadInventory();
    } catch (error) { showToast(error.message, true); }
  });
  document.querySelector("#inventory-clear").addEventListener("click", resetInventoryForm);

  document.querySelector("#loan-form").addEventListener("submit", async event => {
    event.preventDefault();
    const form = event.currentTarget;
    try {
      await api("loans", "POST", formValues(form));
      form.elements.notes.value = "";
      showToast("Pengajuan peminjaman berhasil dikirim.");
      await loadLoans();
    } catch (error) { showToast(error.message, true); }
  });
  document.querySelector("#loan-refresh").addEventListener("click", () =>
    Promise.all([loadLoans(), loadInventory()]).catch(error => showToast(error.message, true)));

  document.querySelector("#damage-form").addEventListener("submit", async event => {
    event.preventDefault();
    const form = event.currentTarget;
    try {
      await api("damage", "POST", formValues(form));
      form.elements.description.value = "";
      showToast("Laporan kerusakan berhasil dikirim.");
      await loadDamage();
    } catch (error) { showToast(error.message, true); }
  });

  document.querySelector("#user-form").addEventListener("submit", async event => {
    event.preventDefault();
    try {
      const values = formValues(event.currentTarget);
      if (userRoleFilter !== "ALL") values.role = userRoleFilter;
      await api("users", "POST", values);
      resetUserForm();
      showToast("Akun berhasil dibuat.");
      await loadUsers();
    } catch (error) { showToast(error.message, true); }
  });
  document.querySelector("#user-update").addEventListener("click", async () => {
    if (selectedUserId === null) return;
    try {
      const values = formValues(document.querySelector("#user-form"));
      if (userRoleFilter !== "ALL") values.role = userRoleFilter;
      await api(`users/${selectedUserId}`, "PUT", values);
      resetUserForm();
      showToast("Akun berhasil diperbarui.");
      await loadUsers();
    } catch (error) { showToast(error.message, true); }
  });
  document.querySelector("#user-delete").addEventListener("click", async () => {
    if (selectedUserId === null || !window.confirm("Hapus akun yang dipilih?")) return;
    try {
      await api(`users/${selectedUserId}`, "DELETE");
      resetUserForm();
      showToast("Akun berhasil dihapus.");
      await loadUsers();
    } catch (error) { showToast(error.message, true); }
  });
  document.querySelector("#user-clear").addEventListener("click", resetUserForm);
  document.querySelector("#users-refresh").addEventListener("click", () =>
    loadUsers().catch(error => showToast(error.message, true)));
  document.querySelector("#users-search").addEventListener("input", () =>
    loadUsers().catch(error => showToast(error.message, true)));
  document.querySelector("#user-form").elements.role.addEventListener("change",
    setUserRoleFields);
  document.querySelector("#reports-refresh").addEventListener("click", () =>
    loadReports().catch(error => showToast(error.message, true)));
  document.querySelector("#profile-form").addEventListener("submit", async event => {
    event.preventDefault();
    try {
      const updated = await api("me", "PUT", formValues(event.currentTarget));
      currentUser = { ...currentUser, ...updated };
      await loadProfile();
      showToast("Profil berhasil diperbarui.");
    } catch (error) { showToast(error.message, true); }
  });

  api("me").then(switchToDashboard).catch(() => showLogin());
})();
