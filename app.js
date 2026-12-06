const conversations = [
  {
    id: "aarav",
    name: "Aarav Mehta",
    status: "online",
    avatar: "A",
    unread: 2,
    messages: [
      { from: "them", text: "Hey, did you start the chat app idea?", time: "10:18" },
      { from: "me", text: "Yes. First screen is coming together now.", time: "10:20" },
      { from: "them", text: "Nice. Keep the message area clean and fast.", time: "10:21" },
    ],
  },
  {
    id: "maya",
    name: "Maya Sharma",
    status: "last seen 5 min ago",
    avatar: "M",
    unread: 0,
    messages: [
      { from: "them", text: "Can we add group chats after the basic version?", time: "09:42" },
      { from: "me", text: "Yes, after login and real-time messages.", time: "09:44" },
    ],
  },
  {
    id: "team",
    name: "Project Team",
    status: "4 members",
    avatar: "P",
    unread: 5,
    messages: [
      { from: "them", text: "Frontend first, backend next.", time: "08:15" },
      { from: "me", text: "That keeps the app easy to understand.", time: "08:17" },
      { from: "them", text: "Exactly. Then Socket.IO can plug into this UI.", time: "08:18" },
    ],
  },
  {
    id: "zara",
    name: "Zara Khan",
    status: "offline",
    avatar: "Z",
    unread: 0,
    messages: [
      { from: "them", text: "Send me the prototype when it is ready.", time: "Yesterday" },
      { from: "me", text: "Done. I will keep it simple and useful.", time: "Yesterday" },
    ],
  },
];

const chatList = document.querySelector("#chatList");
const messages = document.querySelector("#messages");
const searchInput = document.querySelector("#searchInput");
const messageForm = document.querySelector("#messageForm");
const messageInput = document.querySelector("#messageInput");
const activeAvatar = document.querySelector("#activeAvatar");
const activeName = document.querySelector("#activeName");
const activeStatus = document.querySelector("#activeStatus");

let activeId = conversations[0].id;

function getActiveConversation() {
  return conversations.find((conversation) => conversation.id === activeId);
}

function renderChatList() {
  const query = searchInput.value.trim().toLowerCase();
  const visibleConversations = conversations.filter((conversation) =>
    conversation.name.toLowerCase().includes(query),
  );

  chatList.innerHTML = "";

  visibleConversations.forEach((conversation) => {
    const lastMessage = conversation.messages.at(-1);
    const button = document.createElement("button");
    button.className = `chat-card${conversation.id === activeId ? " active" : ""}`;
    button.type = "button";
    button.dataset.id = conversation.id;
    button.innerHTML = `
      <div class="avatar">${conversation.avatar}</div>
      <div class="chat-meta">
        <div class="chat-topline">
          <strong>${conversation.name}</strong>
          <span class="time">${lastMessage.time}</span>
        </div>
        <p class="preview">${lastMessage.text}</p>
      </div>
      ${conversation.unread ? `<span class="unread">${conversation.unread}</span>` : "<span></span>"}
    `;

    button.addEventListener("click", () => {
      activeId = conversation.id;
      conversation.unread = 0;
      render();
    });

    chatList.append(button);
  });
}

function renderMessages() {
  const conversation = getActiveConversation();
  activeAvatar.textContent = conversation.avatar;
  activeName.textContent = conversation.name;
  activeStatus.textContent = conversation.status;
  messages.innerHTML = "";

  conversation.messages.forEach((message) => {
    const row = document.createElement("article");
    row.className = `message-row ${message.from === "me" ? "sent" : "received"}`;
    row.innerHTML = `
      <div class="bubble">
        <div>${message.text}</div>
        <time>${message.time}</time>
      </div>
    `;
    messages.append(row);
  });

  messages.scrollTop = messages.scrollHeight;
}

function render() {
  renderChatList();
  renderMessages();
}

function currentTime() {
  return new Intl.DateTimeFormat("en", {
    hour: "2-digit",
    minute: "2-digit",
  }).format(new Date());
}

messageForm.addEventListener("submit", (event) => {
  event.preventDefault();
  const text = messageInput.value.trim();

  if (!text) {
    return;
  }

  getActiveConversation().messages.push({
    from: "me",
    text,
    time: currentTime(),
  });

  messageInput.value = "";
  render();
});

searchInput.addEventListener("input", renderChatList);

render();
