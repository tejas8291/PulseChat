const functions = require("firebase-functions");
const admin = require("firebase-admin");

admin.initializeApp();

exports.sendChatNotification = functions.firestore
  .document("chats/{chatId}/messages/{messageId}")
  .onCreate(async (snapshot, context) => {
    const message = snapshot.data();
    const chatId = context.params.chatId;
    const senderId = message.senderId;

    if (!senderId) {
      return null;
    }

    const chatRef = admin.firestore().collection("chats").doc(chatId);
    const chatDoc = await chatRef.get();
    if (!chatDoc.exists) {
      return null;
    }

    const chat = chatDoc.data();
    const memberIds = Array.isArray(chat.memberIds) ? chat.memberIds : [];
    const receiverIds = memberIds.filter((uid) => uid && uid !== senderId);
    if (receiverIds.length === 0) {
      return null;
    }

    const senderDoc = await admin.firestore().collection("users").doc(senderId).get();
    const sender = senderDoc.exists ? senderDoc.data() : {};
    const senderName = sender.name || sender.email || "Pulse Chat";
    const body = message.type === "image" ? "Image" : message.text || "New message";
    const titleByUid = chat.titleByUid || {};
    const chatType = chat.type || "direct";

    const sends = [];
    for (const receiverId of receiverIds) {
      const receiverDoc = await admin.firestore().collection("users").doc(receiverId).get();
      if (!receiverDoc.exists) {
        continue;
      }

      const receiver = receiverDoc.data();
      const token = receiver.fcmToken;
      if (!token) {
        continue;
      }

      const chatTitle = titleByUid[receiverId] || chat.title || senderName;
      const notificationTitle = chatType === "group"
        ? `${senderName} in ${chatTitle}`
        : senderName;

      sends.push(admin.messaging().send({
        token,
        notification: {
          title: notificationTitle,
          body
        },
        data: {
          title: notificationTitle,
          body,
          chatId,
          chatTitle,
          chatType,
          chatAvatar: firstLetter(chatTitle)
        },
        android: {
          priority: "high",
          notification: {
            channelId: "pulse_chat_messages",
            sound: "default",
            tag: chatId
          }
        }
      }));
    }

    await Promise.allSettled(sends);
    return null;
  });

function firstLetter(value) {
  if (!value || typeof value !== "string") {
    return "P";
  }
  return value.substring(0, 1).toUpperCase();
}
