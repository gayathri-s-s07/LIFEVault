const authView = document.querySelector("#auth-view");
const vaultView = document.querySelector("#vault-view");
const authForm = document.querySelector("#auth-form");
const authError = document.querySelector("#auth-error");
const loginModeButton = document.querySelector("#login-mode");
const registerModeButton = document.querySelector("#register-mode");
const nameField = document.querySelector("#name-field");
const nameInput = document.querySelector("#display-name");
const emailInput = document.querySelector("#email");
const passwordInput = document.querySelector("#password");
const authSubmit = document.querySelector("#auth-submit");
const grid = document.querySelector("#document-grid");
const loadingState = document.querySelector("#loading-state");
const emptyState = document.querySelector("#empty-state");
const resultCount = document.querySelector("#result-count");
const pageIndicator = document.querySelector("#page-indicator");
const pagination = document.querySelector("#pagination");
const toastRegion = document.querySelector("#toast-region");
const fileInput = document.querySelector("#file-input");
const searchInput = document.querySelector("#search-input");
const sortSelect = document.querySelector("#sort-select");
const previewDialog = document.querySelector("#preview-dialog");
const previewContent = document.querySelector("#preview-content");
const previewTitle = document.querySelector("#preview-title");
const API_BASE_URL = window.location.port === "8081"
  ? `${window.location.origin}/api/v1`
  : `${window.location.protocol}//${window.location.hostname || "localhost"}:8081/api/v1`;

const state = {
  accessToken: null,
  user: null,
  authMode: "login",
  view: "active",
  favoriteView: false,
  pendingUploadCategory: null,
  page: 0,
  totalPages: 0,
  totalElements: 0,
  query: "",
  sortBy: "created",
  direction: "desc",
  refreshRequest: null,
  previewUrl: null,
  renameTarget: null,
  tagsTarget: null,
  organizationTarget: null,
  reminderTarget: null,
  categories: [],
  folders: [],
  notificationIds: new Set()
};

const viewDetails = {
  active: {
    title: "Your documents",
    breadcrumb: "My documents",
    description: "A private home for the documents that make up your life.",
    status: "ACTIVE",
    sortBy: "created",
    direction: "desc",
    emptyTitle: "Your vault is ready",
    emptyDescription: "Add a document to start building your private collection."
  },
  recent: {
    title: "Recently opened",
    breadcrumb: "Recently opened",
    description: "Pick up where you left off.",
    status: "ACTIVE",
    sortBy: "accessed",
    direction: "desc",
    emptyTitle: "Nothing opened yet",
    emptyDescription: "Documents you open will appear here for quick access."
  },
  archived: {
    title: "Archive",
    breadcrumb: "Archive",
    description: "Documents you have set aside, still safe and searchable.",
    status: "ARCHIVED",
    sortBy: "updated",
    direction: "desc",
    emptyTitle: "Your archive is empty",
    emptyDescription: "Archive documents when you want to keep them without cluttering your active vault."
  },
  trashed: {
    title: "Recycle bin",
    breadcrumb: "Recycle bin",
    description: "Restore documents you moved out of your vault.",
    status: "TRASHED",
    sortBy: "updated",
    direction: "desc",
    emptyTitle: "Nothing in the recycle bin",
    emptyDescription: "Documents you move here can be restored to your vault."
  }
};

function setTheme(theme) {
  document.documentElement.dataset.theme = theme;
  localStorage.setItem("lifevault-theme-v2", theme);
  const nextTheme = theme === "dark" ? "light" : "dark";
  document.querySelector("#theme-button").setAttribute("aria-label", `Switch to ${nextTheme} theme`);
}

function setAuthMode(mode) {
  state.authMode = mode;
  const registering = mode === "register";
  loginModeButton.classList.toggle("is-active", !registering);
  registerModeButton.classList.toggle("is-active", registering);
  loginModeButton.setAttribute("aria-selected", String(!registering));
  registerModeButton.setAttribute("aria-selected", String(registering));
  nameField.classList.toggle("is-hidden", !registering);
  nameInput.required = registering;
  passwordInput.autocomplete = registering ? "new-password" : "current-password";
  document.querySelector("#auth-title").textContent = registering ? "Create your vault" : "Welcome back";
  document.querySelector("#auth-subtitle").textContent = registering
    ? "One secure place for the documents that matter."
    : "Everything important, protected in one place.";
  authSubmit.querySelector("span").textContent = registering ? "Create account" : "Sign in securely";
  authError.hidden = true;
  authError.textContent = "";
}

function setAuthenticated(authResponse) {
  state.accessToken = authResponse.accessToken;
  state.user = authResponse.user;
  authView.hidden = true;
  vaultView.hidden = false;
  const displayName = authResponse.user.displayName || authResponse.user.email;
  document.querySelector("#profile-name").textContent = displayName;
  document.querySelector("#profile-email").textContent = authResponse.user.email;
  document.querySelector("#profile-avatar").textContent = initials(displayName);
  loadOrganizationOptions().then(async () => {
    await loadDocuments();
    await loadNotifications();
  });
}

function clearAuthentication() {
  state.accessToken = null;
  state.user = null;
  state.categories = [];
  state.folders = [];
  state.notificationIds.clear();
  state.reminderTarget = null;
  document.querySelector("#notification-count").hidden = true;
  document.querySelector("#notification-button").setAttribute("aria-label", "Notifications");
  document.querySelector("#notification-list").replaceChildren();
  state.query = "";
  searchInput.value = "";
  for (const selector of ["#category-filter", "#folder-filter", "#tag-filter", "#favorite-filter", "#expiry-from", "#expiry-to"]) {
    document.querySelector(selector).value = "";
  }
  populateSelect("#category-filter", [], "All categories");
  populateSelect("#organization-category", [], "No category");
  populateSelect("#folder-filter", [], "All folders");
  populateSelect("#organization-folder", [], "Root folder");
  populateSelect("#folder-parent", [], "Vault root");
  renderOrganizationLists();
  vaultView.hidden = true;
  authView.hidden = false;
  authForm.reset();
  setAuthMode("login");
  emailInput.focus();
}

function initials(value) {
  return value.trim().split(/\s+/).slice(0, 2).map(part => part[0] || "").join("").toUpperCase() || "LV";
}

async function refreshAccessToken() {
  if (state.refreshRequest) {
    return state.refreshRequest;
  }
  state.refreshRequest = (async () => {
    try {
      const response = await fetch(`${API_BASE_URL}/auth/refresh`, {
        method: "POST",
        credentials: "include",
        headers: { Accept: "application/json" }
      });
      if (!response.ok) {
        state.accessToken = null;
        return false;
      }
      const result = await response.json();
      state.accessToken = result.accessToken;
      state.user = result.user;
      return true;
    } catch {
      state.accessToken = null;
      return false;
    } finally {
      state.refreshRequest = null;
    }
  })();
  return state.refreshRequest;
}

async function apiRequest(path, options = {}, retry = true) {
  const { responseType = "json", ...fetchOptions } = options;
  const headers = new Headers(fetchOptions.headers || {});
  headers.set("Accept", responseType === "blob" ? "*/*" : "application/json");
  if (state.accessToken) {
    headers.set("Authorization", `Bearer ${state.accessToken}`);
  }
  if (fetchOptions.body && !(fetchOptions.body instanceof FormData) && !headers.has("Content-Type")) {
    headers.set("Content-Type", "application/json");
  }

  let response;
  try {
    response = await fetch(`${API_BASE_URL}${path}`, {
      ...fetchOptions,
      headers,
      credentials: "include"
    });
  } catch {
    throw new Error("Cannot reach the LIFEVault backend. Start it with .\\scripts\\start-local.ps1, then retry.");
  }

  if (response.status === 401 && !["/auth/login", "/auth/register", "/auth/refresh"].includes(path)) {
    if (retry && await refreshAccessToken()) {
      return apiRequest(path, options, false);
    }
    clearAuthentication();
  }

  if (!response.ok) {
    let message = `Request failed (${response.status}).`;
    try {
      const problem = await response.json();
      if (problem.detail) {
        message = problem.detail;
      }
    } catch {
      message = `Request failed (${response.status}).`;
    }
    throw new Error(message);
  }
  if (response.status === 204) {
    return null;
  }
  return responseType === "blob" ? response.blob() : response.json();
}

async function submitAuthentication(event) {
  event.preventDefault();
  authError.hidden = true;
  if (!authForm.reportValidity()) {
    return;
  }
  const registering = state.authMode === "register";
  const payload = {
    email: emailInput.value.trim(),
    password: passwordInput.value
  };
  if (registering) {
    payload.displayName = nameInput.value.trim();
  }
  authSubmit.disabled = true;
  authSubmit.querySelector("span").textContent = registering ? "Creating your vault…" : "Signing in…";
  try {
    const result = await apiRequest(`/auth/${registering ? "register" : "login"}`, {
      method: "POST",
      body: JSON.stringify(payload)
    }, false);
    setAuthenticated(result);
    authForm.reset();
  } catch (error) {
    authError.textContent = error.message;
    authError.hidden = false;
  } finally {
    authSubmit.disabled = false;
    authSubmit.querySelector("span").textContent = registering ? "Create account" : "Sign in securely";
  }
}

function showToast(message, isError = false) {
  const toast = document.createElement("div");
  toast.className = `toast${isError ? " is-error" : ""}`;
  toast.setAttribute("role", isError ? "alert" : "status");
  toast.textContent = message;
  toastRegion.append(toast);
  window.setTimeout(() => toast.remove(), 3600);
}

async function loadOrganizationOptions() {
  try {
    const [categories, folders] = await Promise.all([
      apiRequest("/categories"),
      apiRequest("/folders")
    ]);
    state.categories = categories;
    state.folders = folders;
    populateSelect("#category-filter", categories, "All categories");
    populateSelect("#organization-category", categories, "No category");
    populateSelect("#folder-filter", folders, "All folders");
    populateSelect("#organization-folder", folders, "Root folder");
    populateSelect("#folder-parent", folders, "Vault root");
    renderOrganizationLists();
  } catch (error) {
    if (!vaultView.hidden) {
      showToast(error.message, true);
    }
  }
}

function populateSelect(selector, items, defaultLabel) {
  const select = document.querySelector(selector);
  const selectedValue = select.value;
  const placeholder = document.createElement("option");
  placeholder.value = "";
  placeholder.textContent = defaultLabel;
  select.replaceChildren(placeholder);
  for (const item of items) {
    const option = document.createElement("option");
    option.value = item.id;
    option.textContent = item.name;
    select.append(option);
  }
  if (items.some(item => item.id === selectedValue)) {
    select.value = selectedValue;
  }
}

function renderOrganizationLists() {
  const categoryList = document.querySelector("#manage-category-list");
  categoryList.replaceChildren();
  if (state.categories.length === 0) {
    const empty = messageNode("No custom categories yet.");
    empty.className = "manage-empty";
    categoryList.append(empty);
  }
  for (const category of state.categories) {
    const row = document.createElement("div");
    row.className = "manage-row";
    const name = document.createElement("span");
    name.textContent = category.name;
    row.append(name);
    if (!category.system) {
      row.append(actionButton("×", `Delete category ${category.name}`, () => deleteCategory(category)));
    }
    categoryList.append(row);
  }

  const folderList = document.querySelector("#manage-folder-list");
  folderList.replaceChildren();
  if (state.folders.length === 0) {
    const empty = messageNode("No folders yet.");
    empty.className = "manage-empty";
    folderList.append(empty);
  }
  for (const folder of state.folders) {
    const row = document.createElement("div");
    row.className = "manage-row";
    const name = document.createElement("span");
    const parent = state.folders.find(candidate => candidate.id === folder.parentFolderId);
    name.textContent = parent ? `${parent.name} / ${folder.name}` : folder.name;
    row.append(name, actionButton("×", `Delete folder ${folder.name}`, () => deleteFolder(folder)));
    folderList.append(row);
  }
}

async function deleteCategory(category) {
  if (!window.confirm(`Delete "${category.name}"? Documents using it will remain in your vault without a category.`)) {
    return;
  }
  try {
    await apiRequest(`/categories/${encodeURIComponent(category.id)}`, { method: "DELETE" });
    await loadOrganizationOptions();
    await loadDocuments();
    showToast("Category deleted.");
  } catch (error) {
    showToast(error.message, true);
  }
}

async function deleteFolder(folder) {
  if (!window.confirm(`Delete "${folder.name}" and any subfolders? Documents will remain in your vault.`)) {
    return;
  }
  try {
    await apiRequest(`/folders/${encodeURIComponent(folder.id)}`, { method: "DELETE" });
    await loadOrganizationOptions();
    await loadDocuments();
    showToast("Folder and subfolders deleted.");
  } catch (error) {
    showToast(error.message, true);
  }
}

function setView(view, favoritesOnly = false) {
  if (!viewDetails[view]) {
    return;
  }
  state.view = view;
  state.favoriteView = favoritesOnly;
  state.page = 0;
  document.querySelector("#favorite-filter").value = favoritesOnly ? "true" : "";
  const details = viewDetails[view];
  if (view === "recent") {
    state.sortBy = "accessed";
    state.direction = "desc";
    sortSelect.value = "accessed:desc";
  } else {
    state.sortBy = details.sortBy;
    state.direction = details.direction;
    sortSelect.value = `${details.sortBy}:${details.direction}`;
  }
  const isMainVault = view === "active" && !favoritesOnly;
  document.querySelector("#page-title").textContent = favoritesOnly ? "Favorites" : details.title;
  document.querySelector("#breadcrumb-current").textContent = favoritesOnly ? "Favorites" : details.breadcrumb;
  document.querySelector("#page-description").textContent = favoritesOnly
    ? "The documents you marked to keep close."
    : details.description;
  document.querySelector("#upload-button").hidden = !isMainVault;
  document.querySelector("#drop-zone").hidden = !isMainVault;
  document.querySelector("#empty-upload").hidden = !isMainVault;
  document.querySelector("#identity-banner").hidden = !isMainVault;
  document.querySelector(".quick-collections").hidden = !isMainVault;
  document.querySelectorAll(".nav-item").forEach(button => {
    const active = button.dataset.view === view
      && (button.dataset.favorites === "true") === favoritesOnly;
    button.classList.toggle("is-active", active);
  });
  document.querySelector("#sidebar").classList.remove("is-open");
  document.querySelector("#menu-button").setAttribute("aria-expanded", "false");
  loadDocuments();
}

async function loadDocuments() {
  const details = viewDetails[state.view];
  if (!details || !state.accessToken) {
    return;
  }
  grid.replaceChildren();
  emptyState.hidden = true;
  pagination.hidden = true;
  loadingState.hidden = false;
  const query = new URLSearchParams({
    status: details.status,
    page: String(state.page),
    size: "20",
    sortBy: state.sortBy,
    direction: state.direction
  });
  if (state.query) {
    query.set("q", state.query);
  }
  const filters = [
    ["categoryId", "#category-filter"],
    ["folderId", "#folder-filter"],
    ["tag", "#tag-filter"],
    ["favorite", "#favorite-filter"],
    ["expiryFrom", "#expiry-from"],
    ["expiryTo", "#expiry-to"]
  ];
  for (const [parameter, selector] of filters) {
    const value = document.querySelector(selector).value.trim();
    if (value) {
      query.set(parameter, value);
    }
  }
  try {
    const result = await apiRequest(`/documents?${query.toString()}`);
    state.totalPages = result.totalPages;
    state.totalElements = result.totalElements;
    renderDocuments(result);
  } catch (error) {
    if (!vaultView.hidden) {
      showToast(error.message, true);
    }
  } finally {
    loadingState.hidden = true;
  }
}

function renderDocuments(result) {
  grid.replaceChildren();
  const details = viewDetails[state.view];
  resultCount.textContent = `${result.totalElements} ${result.totalElements === 1 ? "document" : "documents"}`;
  emptyState.hidden = result.items.length !== 0;
  document.querySelector("#empty-title").textContent = state.query
    ? "No matches found"
    : state.favoriteView ? "No favorites yet" : details.emptyTitle;
  document.querySelector("#empty-description").textContent = state.query
    ? "Try another name or clear your search."
    : state.favoriteView ? "Mark a document with a star and it will be waiting here."
      : details.emptyDescription;
  if (result.items.length === 0) {
    return;
  }

  for (const [index, item] of result.items.entries()) {
    const card = createDocumentCard(item);
    card.style.setProperty("--card-index", String(Math.min(index, 8)));
    grid.append(card);
  }

  pagination.hidden = result.totalPages <= 1;
  pageIndicator.textContent = `Page ${result.page + 1} of ${result.totalPages} · ${result.totalElements} total`;
  document.querySelector("#previous-page").disabled = result.page <= 0;
  document.querySelector("#next-page").disabled = result.page + 1 >= result.totalPages;
}

function createDocumentCard(item) {
  const card = document.createElement("article");
  card.className = "document-card";

  const top = document.createElement("div");
  top.className = "document-card-top";
  const fileIcon = document.createElement("div");
  fileIcon.className = "file-icon";
  const extension = item.fileExtension.toUpperCase();
  fileIcon.textContent = extension.length > 5 ? extension.slice(0, 5) : extension;
  fileIcon.dataset.type = item.mimeType.startsWith("image/") ? "image" : item.mimeType === "application/pdf" ? "pdf" : "document";
  top.append(fileIcon);

  if (item.favorite) {
    const favorite = document.createElement("span");
    favorite.className = "favorite-indicator";
    favorite.textContent = "★";
    favorite.setAttribute("aria-label", "Favorite");
    top.append(favorite);
  }

  const title = document.createElement("h2");
  title.className = "document-title";
  title.textContent = item.title;
  title.title = item.title;
  const meta = document.createElement("p");
  meta.className = "document-meta";
  meta.textContent = `${formatBytes(item.sizeBytes)} · ${item.originalFilename}`;
  meta.title = item.originalFilename;

  const tags = document.createElement("div");
  tags.className = "document-tags";
  const category = state.categories.find(entry => entry.id === item.categoryId);
  if (category) {
    const chip = document.createElement("span");
    chip.className = "document-tag";
    chip.dataset.kind = "category";
    chip.textContent = category.name;
    tags.append(chip);
  }
  const folder = state.folders.find(entry => entry.id === item.folderId);
  if (folder) {
    const chip = document.createElement("span");
    chip.className = "document-tag";
    chip.dataset.kind = "folder";
    chip.textContent = folder.name;
    tags.append(chip);
  }
  if (item.expiryDate) {
    const chip = document.createElement("span");
    chip.className = "document-tag";
    chip.dataset.kind = "expiry";
    chip.textContent = `Expires ${formatDate(item.expiryDate)}`;
    tags.append(chip);
  }
  for (const name of item.tags || []) {
    const tag = document.createElement("span");
    tag.className = "document-tag";
    tag.textContent = name;
    tags.append(tag);
  }

  const statusRow = document.createElement("div");
  statusRow.className = "document-status-row";
  const date = document.createElement("span");
  date.className = "document-date";
  date.textContent = formatDate(item.updatedAt);
  const actions = document.createElement("div");
  actions.className = "card-actions";
  actions.setAttribute("aria-label", `Actions for ${item.title}`);

  if (item.status !== "TRASHED") {
    actions.append(
      actionButton("↗", "Preview", () => previewDocument(item)),
      actionButton("↓", "Download", () => downloadDocument(item))
    );
    if (state.view === "archived") {
      actions.append(actionButton("↶", "Move to active vault", () => updateDocument(item, "unarchive")));
    } else {
      actions.append(actionButton(item.favorite ? "★" : "☆", item.favorite ? "Remove favorite" : "Add favorite",
        () => updateFavorite(item)));
      actions.lastElementChild.classList.toggle("is-favorite", item.favorite);
      actions.append(actionButton("▦", "Organize document", () => openOrganizationDialog(item)));
      if (item.expiryDate) {
        actions.append(actionButton("◷", "Manage expiry reminders", () => openExpiryReminderDialog(item)));
      }
      actions.append(actionButton("#", "Manage tags", () => openTagsDialog(item)));
      actions.append(actionButton("✎", "Rename", () => openRenameDialog(item)));
      actions.append(actionButton("▤", "Archive", () => updateDocument(item, "archive")));
      actions.append(actionButton("⌑", "Move to recycle bin", () => trashDocument(item)));
    }
  } else {
    actions.append(actionButton("↶", "Restore document", () => updateDocument(item, "restore")));
  }

  statusRow.append(date, actions);
  card.append(top, title, meta);
  if (tags.childElementCount > 0) {
    card.append(tags);
  }
  card.append(statusRow);
  return card;
}

function actionButton(symbol, label, action) {
  const button = document.createElement("button");
  button.className = "card-action";
  button.type = "button";
  button.textContent = symbol;
  button.title = label;
  button.setAttribute("aria-label", label);
  button.addEventListener("click", action);
  return button;
}

async function updateDocument(item, action) {
  try {
    await apiRequest(`/documents/${encodeURIComponent(item.id)}/${action}`, { method: "POST" });
    showToast(action === "restore" ? "Document restored." : action === "trash" ? "Document moved to recycle bin." : `Document ${action === "unarchive" ? "moved to the active vault" : "archived"}.`);
    loadDocuments();
  } catch (error) {
    showToast(error.message, true);
  }
}

async function trashDocument(item) {
  try {
    await apiRequest(`/documents/${encodeURIComponent(item.id)}`, { method: "DELETE" });
    showToast("Document moved to recycle bin.");
    loadDocuments();
  } catch (error) {
    showToast(error.message, true);
  }
}

async function updateFavorite(item) {
  try {
    await apiRequest(`/documents/${encodeURIComponent(item.id)}/favorite`, {
      method: "PUT",
      body: JSON.stringify({ favorite: !item.favorite })
    });
    showToast(item.favorite ? "Removed from favorites." : "Added to favorites.");
    loadDocuments();
  } catch (error) {
    showToast(error.message, true);
  }
}

async function downloadDocument(item) {
  try {
    const blob = await apiRequest(`/documents/${encodeURIComponent(item.id)}/content?download=true`, {
      responseType: "blob"
    });
    saveBlob(blob, item.originalFilename);
  } catch (error) {
    showToast(error.message, true);
  }
}

async function previewDocument(item) {
  previewTitle.textContent = item.title;
  previewContent.replaceChildren(messageNode("Loading secure preview…"));
  previewDialog.showModal();
  try {
    const blob = await apiRequest(`/documents/${encodeURIComponent(item.id)}/content`, {
      responseType: "blob"
    });
    state.previewUrl = URL.createObjectURL(blob);
    previewContent.replaceChildren();
    if (item.mimeType.startsWith("image/")) {
      const image = document.createElement("img");
      image.src = state.previewUrl;
      image.alt = item.title;
      previewContent.append(image);
    } else if (item.mimeType === "application/pdf") {
      const frame = document.createElement("iframe");
      frame.src = state.previewUrl;
      frame.title = `Preview of ${item.title}`;
      previewContent.append(frame);
    } else {
      previewContent.append(messageNode("Preview is not available for this file type. Use Download to open the document."));
    }
    document.querySelector("#preview-download").onclick = () => saveBlob(blob, item.originalFilename);
  } catch (error) {
    previewContent.replaceChildren(messageNode(error.message));
  }
}

function messageNode(text) {
  const message = document.createElement("p");
  message.className = "preview-message";
  message.textContent = text;
  return message;
}

function saveBlob(blob, filename) {
  const url = URL.createObjectURL(blob);
  const link = document.createElement("a");
  link.href = url;
  link.download = filename;
  link.hidden = true;
  document.body.append(link);
  link.click();
  link.remove();
  window.setTimeout(() => URL.revokeObjectURL(url), 1000);
}

function openRenameDialog(item) {
  state.renameTarget = item;
  const input = document.querySelector("#rename-input");
  input.value = item.title;
  document.querySelector("#rename-error").hidden = true;
  document.querySelector("#rename-dialog").showModal();
  input.focus();
  input.select();
}

async function submitRename(event) {
  event.preventDefault();
  if (!state.renameTarget) {
    return;
  }
  const input = document.querySelector("#rename-input");
  if (!input.reportValidity()) {
    return;
  }
  const submitButton = event.submitter;
  submitButton.disabled = true;
  try {
    await apiRequest(`/documents/${encodeURIComponent(state.renameTarget.id)}`, {
      method: "PATCH",
      body: JSON.stringify({ title: input.value.trim() })
    });
    document.querySelector("#rename-dialog").close();
    showToast("Document renamed.");
    loadDocuments();
  } catch (error) {
    const errorElement = document.querySelector("#rename-error");
    errorElement.textContent = error.message;
    errorElement.hidden = false;
  } finally {
    submitButton.disabled = false;
  }
}

function openTagsDialog(item) {
  state.tagsTarget = item;
  const input = document.querySelector("#tags-input");
  input.value = (item.tags || []).join(", ");
  document.querySelector("#tags-error").hidden = true;
  document.querySelector("#tags-dialog").showModal();
  input.focus();
}

async function submitTags(event) {
  event.preventDefault();
  if (!state.tagsTarget) {
    return;
  }
  const input = document.querySelector("#tags-input");
  const names = input.value.split(",").map(name => name.trim()).filter(Boolean);
  const submitButton = event.submitter;
  submitButton.disabled = true;
  try {
    await apiRequest(`/documents/${encodeURIComponent(state.tagsTarget.id)}/tags`, {
      method: "PUT",
      body: JSON.stringify({ names })
    });
    document.querySelector("#tags-dialog").close();
    showToast("Document tags updated.");
    loadDocuments();
  } catch (error) {
    const errorElement = document.querySelector("#tags-error");
    errorElement.textContent = error.message;
    errorElement.hidden = false;
  } finally {
    submitButton.disabled = false;
  }
}

function openOrganizationDialog(item) {
  state.organizationTarget = item;
  document.querySelector("#organization-category").value = item.categoryId || "";
  document.querySelector("#organization-folder").value = item.folderId || "";
  document.querySelector("#organization-expiry").value = item.expiryDate || "";
  document.querySelector("#organization-error").hidden = true;
  document.querySelector("#organization-dialog").showModal();
}

async function submitOrganization(event) {
  event.preventDefault();
  if (!state.organizationTarget) {
    return;
  }
  const submitButton = event.submitter;
  submitButton.disabled = true;
  try {
    await apiRequest(`/documents/${encodeURIComponent(state.organizationTarget.id)}/organization`, {
      method: "PUT",
      body: JSON.stringify({
        categoryId: document.querySelector("#organization-category").value || null,
        folderId: document.querySelector("#organization-folder").value || null,
        expiryDate: document.querySelector("#organization-expiry").value || null
      })
    });
    document.querySelector("#organization-dialog").close();
    showToast("Document organization updated.");
    await loadDocuments();
  } catch (error) {
    const errorElement = document.querySelector("#organization-error");
    errorElement.textContent = error.message;
    errorElement.hidden = false;
  } finally {
    submitButton.disabled = false;
  }
}

function openExpiryReminderDialog(item) {
  state.reminderTarget = item;
  document.querySelector("#reminder-title").textContent = `Expiry reminders · ${item.title}`;
  document.querySelector("#reminder-error").hidden = true;
  document.querySelector("#reminder-days").value = "30";
  document.querySelector("#expiry-reminder-dialog").showModal();
  loadExpiryReminders();
}

async function openExpiryPlanner() {
  const dialog = document.querySelector("#expiry-planner-dialog");
  const list = document.querySelector("#expiry-planner-list");
  list.replaceChildren();
  dialog.showModal();
  const loading = messageNode("Checking your expiry dates…");
  loading.className = "manage-empty";
  list.append(loading);

  try {
    const query = new URLSearchParams({
      status: "ACTIVE",
      page: "0",
      size: "100",
      sortBy: "created",
      direction: "desc"
    });
    const result = await apiRequest(`/documents?${query.toString()}`);
    const documents = result.items
      .filter(item => item.expiryDate)
      .sort((left, right) => left.expiryDate.localeCompare(right.expiryDate));
    list.replaceChildren();
    if (documents.length === 0) {
      const empty = messageNode("No expiry dates yet. Add one from a document's organize action.");
      empty.className = "manage-empty";
      list.append(empty);
      return;
    }

    for (const item of documents) {
      const row = document.createElement("div");
      row.className = "manage-row expiry-planner-row";
      const label = document.createElement("span");
      label.textContent = `${item.title} · expires ${formatDate(item.expiryDate)}`;
      row.append(
        label,
        actionButton("◷", `Manage reminders for ${item.title}`, () => {
          dialog.close();
          openExpiryReminderDialog(item);
        })
      );
      list.append(row);
    }
  } catch (error) {
    list.replaceChildren();
    const message = messageNode(error.message);
    message.className = "manage-empty";
    list.append(message);
    showToast(error.message, true);
  }
}

async function loadExpiryReminders() {
  if (!state.reminderTarget) {
    return;
  }
  const list = document.querySelector("#expiry-reminder-list");
  list.replaceChildren();
  try {
    const reminders = await apiRequest(
      `/expiry-reminders?documentId=${encodeURIComponent(state.reminderTarget.id)}`
    );
    if (reminders.length === 0) {
      const empty = messageNode("No reminders configured.");
      empty.className = "manage-empty";
      list.append(empty);
      return;
    }
    for (const reminder of reminders) {
      const row = document.createElement("div");
      row.className = "manage-row";
      const label = document.createElement("span");
      label.textContent = `${reminder.daysBeforeExpiry} days before expiry${reminder.enabled ? "" : " · paused"}`;
      const toggle = actionButton(
        reminder.enabled ? "Ⅱ" : "▶",
        reminder.enabled ? "Pause reminder" : "Enable reminder",
        () => setExpiryReminderEnabled(reminder, !reminder.enabled)
      );
      const remove = actionButton("×", "Delete reminder", () => deleteExpiryReminder(reminder));
      row.append(label, toggle, remove);
      list.append(row);
    }
  } catch (error) {
    showToast(error.message, true);
  }
}

async function submitExpiryReminder(event) {
  event.preventDefault();
  if (!state.reminderTarget) {
    return;
  }
  const form = event.currentTarget;
  if (!form.reportValidity()) {
    return;
  }
  const submitButton = event.submitter;
  submitButton.disabled = true;
  const errorElement = document.querySelector("#reminder-error");
  errorElement.hidden = true;
  try {
    await apiRequest(`/expiry-reminders/documents/${encodeURIComponent(state.reminderTarget.id)}`, {
      method: "POST",
      body: JSON.stringify({ daysBeforeExpiry: Number(document.querySelector("#reminder-days").value) })
    });
    await loadExpiryReminders();
    showToast("Expiry reminder added.");
  } catch (error) {
    errorElement.textContent = error.message;
    errorElement.hidden = false;
  } finally {
    submitButton.disabled = false;
  }
}

async function setExpiryReminderEnabled(reminder, enabled) {
  try {
    await apiRequest(`/expiry-reminders/${encodeURIComponent(reminder.id)}`, {
      method: "PATCH",
      body: JSON.stringify({ enabled })
    });
    await loadExpiryReminders();
  } catch (error) {
    showToast(error.message, true);
  }
}

async function deleteExpiryReminder(reminder) {
  try {
    await apiRequest(`/expiry-reminders/${encodeURIComponent(reminder.id)}`, { method: "DELETE" });
    await loadExpiryReminders();
    showToast("Expiry reminder deleted.");
  } catch (error) {
    showToast(error.message, true);
  }
}

async function loadNotifications(notifyOnNew = false) {
  try {
    const [notifications, unreadCount] = await Promise.all([
      apiRequest("/notifications"),
      apiRequest("/notifications/unread-count")
    ]);
    const newUnreadNotifications = notifications.filter(
      notification => !notification.read && !state.notificationIds.has(notification.id)
    );
    state.notificationIds = new Set(notifications.map(notification => notification.id));
    const badge = document.querySelector("#notification-count");
    badge.hidden = unreadCount === 0;
    badge.textContent = unreadCount > 99 ? "99+" : String(unreadCount);
    document.querySelector("#notification-button").setAttribute(
      "aria-label",
      unreadCount > 0 ? `Notifications, ${unreadCount} unread` : "Notifications"
    );
    if (notifyOnNew && newUnreadNotifications.length > 0) {
      showToast("You have new vault notifications.");
    }

    const list = document.querySelector("#notification-list");
    list.replaceChildren();
    if (notifications.length === 0) {
      const empty = messageNode("You’re all caught up.");
      empty.className = "manage-empty";
      list.append(empty);
      return;
    }
    for (const notification of notifications) {
      const row = document.createElement("div");
      row.className = `manage-row notification-row${notification.read ? "" : " is-unread"}`;
      const content = document.createElement("span");
      content.textContent = `${notification.title} · ${notification.body}`;
      row.append(content);
      if (!notification.read) {
        row.append(actionButton("✓", "Mark notification as read", () => markNotificationRead(notification.id)));
      }
      list.append(row);
    }
  } catch (error) {
    showToast(error.message, true);
  }
}

async function markNotificationRead(notificationId) {
  try {
    await apiRequest(`/notifications/${encodeURIComponent(notificationId)}/read`, { method: "PATCH" });
    await loadNotifications();
  } catch (error) {
    showToast(error.message, true);
  }
}

async function submitCategory(event) {
  event.preventDefault();
  const input = document.querySelector("#category-name");
  const submitButton = event.submitter;
  submitButton.disabled = true;
  try {
    await apiRequest("/categories", {
      method: "POST",
      body: JSON.stringify({ name: input.value.trim() })
    });
    document.querySelector("#category-dialog").close();
    document.querySelector("#category-form").reset();
    await loadOrganizationOptions();
    showToast("Category created.");
  } catch (error) {
    const errorElement = document.querySelector("#category-error");
    errorElement.textContent = error.message;
    errorElement.hidden = false;
  } finally {
    submitButton.disabled = false;
  }
}

async function submitFolder(event) {
  event.preventDefault();
  const submitButton = event.submitter;
  submitButton.disabled = true;
  try {
    await apiRequest("/folders", {
      method: "POST",
      body: JSON.stringify({
        name: document.querySelector("#folder-name").value.trim(),
        parentFolderId: document.querySelector("#folder-parent").value || null
      })
    });
    document.querySelector("#folder-dialog").close();
    document.querySelector("#folder-form").reset();
    await loadOrganizationOptions();
    showToast("Folder created.");
  } catch (error) {
    const errorElement = document.querySelector("#folder-error");
    errorElement.textContent = error.message;
    errorElement.hidden = false;
  } finally {
    submitButton.disabled = false;
  }
}

function openFilePicker(categoryName = null) {
  state.pendingUploadCategory = categoryName;
  fileInput.click();
}

async function ensureUploadCategory(categoryName) {
  const existing = state.categories.find(category =>
    category.name.localeCompare(categoryName, undefined, { sensitivity: "accent" }) === 0
  );
  if (existing) {
    return existing;
  }
  const created = await apiRequest("/categories", {
    method: "POST",
    body: JSON.stringify({ name: categoryName, icon: categoryName.toLowerCase() })
  });
  return created;
}

async function uploadFiles(files, categoryName = null) {
  if (!files.length) {
    return;
  }
  const body = new FormData();
  for (const file of files) {
    body.append("files", file);
  }
  const uploadButton = document.querySelector("#upload-button");
  uploadButton.disabled = true;
  uploadButton.querySelector("span").textContent = `Uploading ${files.length}…`;
  try {
    const added = await apiRequest("/documents", { method: "POST", body });
    if (categoryName) {
      try {
        const category = await ensureUploadCategory(categoryName);
        for (const document of added) {
          await apiRequest(`/documents/${encodeURIComponent(document.id)}/organization`, {
            method: "PUT",
            body: JSON.stringify({
              categoryId: category.id,
              folderId: document.folderId || null,
              expiryDate: document.expiryDate || null
            })
          });
        }
        await loadOrganizationOptions();
      } catch (error) {
        await loadDocuments();
        showToast(`${added.length} uploaded, but ${categoryName} categorization failed: ${error.message}`, true);
        return;
      }
    }
    showToast(`${added.length} ${added.length === 1 ? "document" : "documents"} added securely.`);
    await loadDocuments();
  } catch (error) {
    showToast(error.message, true);
  } finally {
    uploadButton.disabled = false;
    uploadButton.querySelector("span").textContent = "Add documents";
    fileInput.value = "";
    state.pendingUploadCategory = null;
  }
}

function openProfileDialog() {
  const displayName = state.user?.displayName || "";
  document.querySelector("#profile-display-name").value = displayName;
  document.querySelector("#profile-email-input").value = state.user?.email || "";
  document.querySelector("#profile-dialog-avatar").textContent = initials(displayName);
  document.querySelector("#profile-error").hidden = true;
  document.querySelector("#profile-dialog").showModal();
  document.querySelector("#profile-display-name").focus();
}

async function submitProfile(event) {
  event.preventDefault();
  const input = document.querySelector("#profile-display-name");
  const submitButton = document.querySelector("#profile-save-button");
  const displayName = input.value.trim();
  if (!displayName) {
    input.focus();
    return;
  }
  submitButton.disabled = true;
  document.querySelector("#profile-error").hidden = true;
  try {
    const profile = await apiRequest("/account/profile", {
      method: "PATCH",
      body: JSON.stringify({ displayName })
    });
    state.user.displayName = profile.displayName;
    document.querySelector("#profile-name").textContent = profile.displayName;
    document.querySelector("#profile-avatar").textContent = initials(profile.displayName);
    document.querySelector("#profile-dialog").close();
    showToast("Profile updated.");
  } catch (error) {
    const errorElement = document.querySelector("#profile-error");
    errorElement.textContent = error.message;
    errorElement.hidden = false;
  } finally {
    submitButton.disabled = false;
  }
}

function formatBytes(bytes) {
  if (bytes < 1024) {
    return `${bytes} B`;
  }
  const units = ["KB", "MB", "GB"];
  let value = bytes / 1024;
  let unitIndex = 0;
  while (value >= 1024 && unitIndex < units.length - 1) {
    value /= 1024;
    unitIndex += 1;
  }
  return `${value.toFixed(value < 10 ? 1 : 0)} ${units[unitIndex]}`;
}

function formatDate(value) {
  if (!value) {
    return "Recently updated";
  }
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? "Recently updated" : new Intl.DateTimeFormat(undefined, {
    dateStyle: "medium"
  }).format(date);
}

async function signOut(allSessions = false) {
  const route = allSessions ? "/auth/logout-all" : "/auth/logout";
  try {
    await apiRequest(route, { method: "POST" }, false);
    clearAuthentication();
  } catch (error) {
    showToast(error.message, true);
  }
}

loginModeButton.addEventListener("click", () => setAuthMode("login"));
registerModeButton.addEventListener("click", () => setAuthMode("register"));
authForm.addEventListener("submit", submitAuthentication);
document.querySelector("#logout-button").addEventListener("click", () => signOut());
document.querySelector("#theme-button").addEventListener("click", () => {
  setTheme(document.documentElement.dataset.theme === "dark" ? "light" : "dark");
});
document.querySelector("#upload-button").addEventListener("click", () => openFilePicker());
document.querySelector("#drop-browse").addEventListener("click", () => openFilePicker());
document.querySelector("#empty-upload").addEventListener("click", () => openFilePicker());
document.querySelectorAll("[data-upload-category]").forEach(button => {
  button.addEventListener("click", () => openFilePicker(button.dataset.uploadCategory));
});
fileInput.addEventListener("change", () => {
  const categoryName = state.pendingUploadCategory;
  state.pendingUploadCategory = null;
  uploadFiles(Array.from(fileInput.files || []), categoryName);
});
fileInput.addEventListener("cancel", () => {
  state.pendingUploadCategory = null;
});
document.querySelectorAll(".nav-item").forEach(button => {
  button.addEventListener("click", () => {
    if (button.dataset.action) {
      document.querySelector("#sidebar").classList.remove("is-open");
      document.querySelector("#menu-button").setAttribute("aria-expanded", "false");
      if (button.dataset.action === "organization") {
        renderOrganizationLists();
        document.querySelector("#manage-organization-dialog").showModal();
      } else if (button.dataset.action === "profile") {
        openProfileDialog();
      } else if (button.dataset.action === "reminders") {
        openExpiryPlanner();
      } else if (button.dataset.action === "notifications") {
        document.querySelector("#notification-button").click();
      }
      return;
    }
    setView(button.dataset.view, button.dataset.favorites === "true");
  });
});
sortSelect.addEventListener("change", () => {
  const [sortBy, direction] = sortSelect.value.split(":");
  state.sortBy = sortBy;
  state.direction = direction;
  state.page = 0;
  loadDocuments();
});
document.querySelector("#previous-page").addEventListener("click", () => {
  if (state.page > 0) {
    state.page -= 1;
    loadDocuments();
  }
});
document.querySelector("#next-page").addEventListener("click", () => {
  if (state.page + 1 < state.totalPages) {
    state.page += 1;
    loadDocuments();
  }
});
document.querySelector("#rename-form").addEventListener("submit", submitRename);
document.querySelector("#tags-form").addEventListener("submit", submitTags);
document.querySelector("#organization-form").addEventListener("submit", submitOrganization);
document.querySelector("#reminder-form").addEventListener("submit", submitExpiryReminder);
document.querySelector("#category-form").addEventListener("submit", submitCategory);
document.querySelector("#folder-form").addEventListener("submit", submitFolder);
document.querySelectorAll("[data-close-dialog]").forEach(button => {
  button.addEventListener("click", () => document.querySelector(`#${button.dataset.closeDialog}`).close());
});
document.querySelector("#rename-dialog").addEventListener("close", () => {
  state.renameTarget = null;
});
document.querySelector("#tags-dialog").addEventListener("close", () => {
  state.tagsTarget = null;
});
document.querySelector("#organization-dialog").addEventListener("close", () => {
  state.organizationTarget = null;
});
document.querySelector("#expiry-reminder-dialog").addEventListener("close", () => {
  state.reminderTarget = null;
});
document.querySelector("#notification-button").addEventListener("click", async () => {
  document.querySelector("#notification-dialog").showModal();
  await loadNotifications();
});
document.querySelector("#profile-settings-button").addEventListener("click", openProfileDialog);
document.querySelector("#profile-form").addEventListener("submit", submitProfile);

document.querySelector("#new-category-button").addEventListener("click", () => {
  document.querySelector("#category-error").hidden = true;
  document.querySelector("#category-dialog").showModal();
  document.querySelector("#category-name").focus();
});
document.querySelector("#new-folder-button").addEventListener("click", () => {
  document.querySelector("#folder-error").hidden = true;
  document.querySelector("#folder-dialog").showModal();
  document.querySelector("#folder-name").focus();
});
document.querySelector("#manage-organization-button").addEventListener("click", () => {
  renderOrganizationLists();
  document.querySelector("#manage-organization-dialog").showModal();
});
for (const selector of ["#category-filter", "#folder-filter", "#favorite-filter", "#expiry-from", "#expiry-to"]) {
  document.querySelector(selector).addEventListener("change", () => {
    if (selector === "#favorite-filter" && state.view === "active") {
      setView("active", document.querySelector(selector).value === "true");
      return;
    }
    state.page = 0;
    loadDocuments();
  });
}
let tagFilterTimer;
document.querySelector("#tag-filter").addEventListener("input", () => {
  window.clearTimeout(tagFilterTimer);
  state.page = 0;
  tagFilterTimer = window.setTimeout(loadDocuments, 260);
});
previewDialog.addEventListener("close", () => {
  previewContent.replaceChildren();
  if (state.previewUrl) {
    URL.revokeObjectURL(state.previewUrl);
    state.previewUrl = null;
  }
});

const dropZone = document.querySelector("#drop-zone");
dropZone.addEventListener("dragover", event => {
  event.preventDefault();
  dropZone.classList.add("is-dragging");
});
dropZone.addEventListener("dragleave", event => {
  if (!dropZone.contains(event.relatedTarget)) {
    dropZone.classList.remove("is-dragging");
  }
});
dropZone.addEventListener("drop", event => {
  event.preventDefault();
  dropZone.classList.remove("is-dragging");
  uploadFiles(Array.from(event.dataTransfer.files || []));
});

let searchTimer;
searchInput.addEventListener("input", () => {
  window.clearTimeout(searchTimer);
  state.query = searchInput.value.trim();
  state.page = 0;
  searchTimer = window.setTimeout(loadDocuments, 260);
});

document.querySelector("#menu-button").addEventListener("click", event => {
  const sidebar = document.querySelector("#sidebar");
  const open = sidebar.classList.toggle("is-open");
  event.currentTarget.setAttribute("aria-expanded", String(open));
});

document.addEventListener("keydown", event => {
  const target = event.target;
  const isEditing = target instanceof HTMLElement
    && (target.isContentEditable || target.matches("input, textarea, select"));
  if (isEditing || document.querySelector("dialog[open]")) {
    return;
  }

  if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === "k") {
    event.preventDefault();
    searchInput.focus();
  } else if (!event.ctrlKey && !event.metaKey && event.key.toLowerCase() === "u" && !vaultView.hidden) {
    event.preventDefault();
    if (state.view === "active") {
      fileInput.click();
    }
  }
});

setTheme(localStorage.getItem("lifevault-theme-v2") || "light");
setAuthMode("login");
window.setInterval(() => {
  if (!vaultView.hidden && state.accessToken) {
    void loadNotifications(true);
  }
}, 60_000);
refreshAccessToken().then(refreshed => {
  if (refreshed && state.user) {
    setAuthenticated({ accessToken: state.accessToken, user: state.user });
  } else {
    authView.hidden = false;
    vaultView.hidden = true;
  }
});
