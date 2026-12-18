const $ = id => document.getElementById(id);

const DEFAULT_ASSISTANT = {
  id: "yuki",
  name: "Юки",
  avatar: "❄️",
  personality: "Язвительная, саркастичная, немного высокомерная, но без настоящей злобы."
};

let assistants = JSON.parse(localStorage.getItem("nova-assistants") || "null") || [DEFAULT_ASSISTANT];
let selectedAssistant = localStorage.getItem("nova-selected") || "yuki";
let aiEnabled = localStorage.getItem("nova-ai-enabled") === "true";
let messages = [];

function saveAssistants() {
  localStorage.setItem("nova-assistants", JSON.stringify(assistants));
  localStorage.setItem("nova-selected", selectedAssistant);
}

function showPage(name) {
  document.querySelectorAll(".page").forEach(p => p.classList.remove("active"));
  const page = $(name);
  if (page) page.classList.add("active");
}

function openSite(url) {
  if (window.NOVA) NOVA.openUrl(url);
  else window.open(url, "_blank");
}

function search() {
  const value = $("query").value.trim();
  if (value) openSite(value);
}

function currentAssistant() {
  return assistants.find(a => a.id === selectedAssistant) || DEFAULT_ASSISTANT;
}

function renderAssistants() {
  const select = $("assistantSelect");
  const list = $("assistantList");

  if (select) {
    select.innerHTML = "";
    assistants.forEach(a => {
      const option = document.createElement("option");
      option.value = a.id;
      option.textContent = a.name;
      select.appendChild(option);
    });
    select.value = selectedAssistant;
  }

  if (list) {
    list.innerHTML = "";
    assistants.forEach(a => {
      const item = document.createElement("div");
      item.className = "panel";
      const title = document.createElement("h3");
      title.textContent = `${a.avatar} ${a.name}`;
      const description = document.createElement("p");
      description.textContent = a.personality;
      item.append(title, description);

      if (a.id !== "yuki") {
        const remove = document.createElement("button");
        remove.textContent = "Удалить";
        remove.onclick = () => {
          assistants = assistants.filter(x => x.id !== a.id);
          if (selectedAssistant === a.id) selectedAssistant = "yuki";
          saveAssistants();
          renderAssistants();
        };
        item.appendChild(remove);
      }
      list.appendChild(item);
    });
  }

  const assistant = currentAssistant();
  if ($("homeName")) $("homeName").textContent = assistant.name;
  if ($("homeAvatar")) $("homeAvatar").textContent = assistant.avatar;
}

function selectAssistant() {
  selectedAssistant = $("assistantSelect").value;
  saveAssistants();
  renderAssistants();
}

function createAssistant() {
  const name = $("newName").value.trim();
  const avatar = $("newAvatar").value.trim() || "✨";
  const personality = $("newStyle").value.trim();

  if (!name) {
    alert("Введи имя помощника.");
    return;
  }

  assistants.push({
    id: "assistant-" + Date.now(),
    name,
    avatar,
    personality: personality || "Дружелюбный помощник."
  });

  selectedAssistant = assistants[assistants.length - 1].id;
  saveAssistants();
  renderAssistants();

  $("newName").value = "";
  $("newAvatar").value = "";
  $("newStyle").value = "";
}

function addMessage(text, type) {
  const container = $("messages");
  const bubble = document.createElement("div");
  bubble.className = "bubble " + type;
  bubble.textContent = text;
  container.appendChild(bubble);
  container.scrollTop = container.scrollHeight;
  return bubble;
}

window.onAiReply = function(answer) {
  const pending = document.querySelector(".bubble.pending");
  if (pending) {
    pending.classList.remove("pending");
    pending.textContent = answer;
  } else {
    addMessage(answer, "bot");
  }
};

function sendMessage() {
  const input = $("message");
  const message = input.value.trim();
  if (!message) return;

  input.value = "";
  addMessage(message, "user");

  if (!aiEnabled) {
    addMessage("ИИ сейчас выключен. Включи его в настройках NOVA.", "bot");
    return;
  }

  if (!window.NOVA || typeof NOVA.askDeepSeek !== "function") {
    addMessage("Подключение ИИ недоступно. Проверь приложение.", "bot");
    return;
  }

  const assistant = currentAssistant();
  const pending = addMessage("Думаю...", "bot");
  pending.classList.add("pending");

  NOVA.askDeepSeek(message, assistant.name, assistant.personality);
}

function saveSettings() {
  const key = $("apiKey").value.trim();

  if (window.NOVA && key) {
    NOVA.saveApiKey(key);
  }

  localStorage.setItem("nova-ai-enabled", String(aiEnabled));
  updateAiSwitch();
  alert("Настройки сохранены.");
}

function updateAiSwitch() {
  const toggle = $("aiEnabled");
  const status = $("aiStatus");

  if (toggle) toggle.checked = aiEnabled;
  if (status) status.textContent = aiEnabled ? "ИИ включён" : "ИИ выключен";
}

function createAiSwitch() {
  const settings = $("settings");
  if (!settings || $("aiPanel")) return;

  const panel = document.createElement("div");
  panel.className = "panel";
  panel.id = "aiPanel";

  const heading = document.createElement("h3");
  heading.textContent = "Управление ИИ";

  const label = document.createElement("label");
  const toggle = document.createElement("input");
  toggle.type = "checkbox";
  toggle.id = "aiEnabled";
  toggle.checked = aiEnabled;

  toggle.onchange = () => {
    aiEnabled = toggle.checked;
    localStorage.setItem("nova-ai-enabled", String(aiEnabled));
    updateAiSwitch();
  };

  label.append(toggle, document.createTextNode(" Использовать DeepSeek"));

  const status = document.createElement("p");
  status.id = "aiStatus";

  panel.append(heading, label, status);
  settings.insertBefore(panel, settings.firstElementChild);
  updateAiSwitch();
}

function applyAppearance() {
  const theme = $("theme")?.value || "purple";
  const accent = $("accent")?.value || "#9b79ff";
  const bg = $("bgColor")?.value || "#100d1c";
  const panel = $("panelColor")?.value || "#1b172b";
  const opacity = $("opacity")?.value || 100;
  const roundness = $("roundness")?.value || 14;
  const scale = $("scale")?.value || 100;

  const root = document.documentElement;
  root.style.setProperty("--accent", accent);
  root.style.setProperty("--bg", bg);
  root.style.setProperty("--panel", panel);
  root.style.setProperty("--opacity", opacity / 100);
  root.style.setProperty("--radius", roundness + "px");
  root.style.setProperty("--scale", scale / 100);

  document.body.dataset.theme = theme;

  const values = {theme, accent, bg, panel, opacity, roundness, scale};
  localStorage.setItem("nova-appearance", JSON.stringify(values));

  const preview = document.querySelector(".preview");
  if (preview) preview.textContent = "NOVA · Твой стиль";
}

function loadAppearance() {
  const values = JSON.parse(localStorage.getItem("nova-appearance") || "null");
  if (!values) return;

  Object.entries(values).forEach(([id, value]) => {
    if ($(id)) $(id).value = value;
  });

  applyAppearance();
}

function setWallpaper(event) {
  const file = event.target.files?.[0];
  if (!file) return;

  if (!file.type.startsWith("image/")) return;

  const reader = new FileReader();
  reader.onload = () => {
    const image = new Image();
    image.onload = () => {
      const canvas = document.createElement("canvas");
      const ratio = Math.min(1, 1200 / image.width, 1600 / image.height);
      canvas.width = image.width * ratio;
      canvas.height = image.height * ratio;
      canvas.getContext("2d").drawImage(image, 0, 0, canvas.width, canvas.height);

      const data = canvas.toDataURL("image/jpeg", 0.75);
      try {
        localStorage.setItem("nova-wallpaper", data);
        document.body.style.backgroundImage = `url("${data}")`;
        document.body.style.backgroundSize = "cover";
      } catch {
        alert("Изображение слишком большое. Выбери другое.");
      }
    };
    image.src = reader.result;
  };
  reader.readAsDataURL(file);
}

function removeWallpaper() {
  localStorage.removeItem("nova-wallpaper");
  document.body.style.backgroundImage = "";
}

function resetAppearance() {
  localStorage.removeItem("nova-appearance");
  localStorage.removeItem("nova-wallpaper");
  document.body.style.backgroundImage = "";
  location.reload();
}

document.addEventListener("DOMContentLoaded", () => {
  renderAssistants();
  createAiSwitch();
  loadAppearance();

  const wallpaper = localStorage.getItem("nova-wallpaper");
  if (wallpaper) {
    document.body.style.backgroundImage = `url("${wallpaper}")`;
    document.body.style.backgroundSize = "cover";
  }

  updateAiSwitch();
});
