import { CHANNELS } from "./channels.js";

const COUNTRIES = [
  ["us", "🇺🇸", "США", "USA"],
  ["gb", "🇬🇧", "Великобритания", "United Kingdom"],
  ["de", "🇩🇪", "Германия", "Germany"],
  ["fr", "🇫🇷", "Франция", "France"],
  ["es", "🇪🇸", "Испания", "Spain"],
  ["it", "🇮🇹", "Италия", "Italy"],
  ["bg", "🇧🇬", "Болгария", "Bulgaria"],
  ["eg", "🇪🇬", "Египет", "Egypt"],
  ["ro", "🇷🇴", "Румыния", "Romania"],
  ["cz", "🇨🇿", "Чехия", "Czech Republic"],
  ["pl", "🇵🇱", "Польша", "Poland"],
  ["gr", "🇬🇷", "Греция", "Greece"],
  ["at", "🇦🇹", "Австрия", "Austria"],
  ["ie", "🇮🇪", "Ирландия", "Ireland"],
  ["hr", "🇭🇷", "Хорватия", "Croatia"],
  ["rs", "🇷🇸", "Сербия", "Serbia"],
  ["jp", "🇯🇵", "Япония", "Japan"],
  ["cn", "🇨🇳", "Китай", "China"],
  ["in", "🇮🇳", "Индия", "India"],
  ["br", "🇧🇷", "Бразилия", "Brazil"],
  ["ca", "🇨🇦", "Канада", "Canada"],
  ["au", "🇦🇺", "Австралия", "Australia"],
  ["tr", "🇹🇷", "Турция", "Turkey"],
  ["ae", "🇦🇪", "ОАЭ", "UAE"],
  ["sg", "🇸🇬", "Сингапур", "Singapore"],
];

const CATEGORIES = [
  ["politics", "🏛", "Политика", "Politics", "решения власти, выборы, международные отношения"],
  ["economy", "💼", "Экономика", "Economy", "рынки, бизнес, валюта, макроэкономика"],
  ["technology", "💡", "Технологии", "Technology", "стартапы, ИИ, телеком, цифровые сервисы"],
  ["security", "🛡", "Безопасность", "Security", "риски, кибербезопасность, чрезвычайные события"],
  ["sports", "⚽", "Спорт", "Sports", "результаты, трансферы, главные турниры"],
  ["culture", "🎭", "Культура", "Culture", "кино, музыка, медиа, события и афиша"],
];

const TIERS = [
  ["test", "🧪", "TEST", 1, "Тестовый доступ за 1 звезду"],
  ["basic", "⭐", "BASIC", 200, "Базовый доступ: главные новости и ежедневная подборка"],
  ["standard", "🚀", "STANDARD", 1200, "Стандарт: больше источников, аналитика и быстрые алерты"],
  ["premium", "👑", "PREMIUM", 3500, "Премиум: эксклюзивные материалы, расширенные обзоры и все алерты"],
];

export default {
  async fetch(request, env, ctx) {
    const url = new URL(request.url);

    if (request.method === "GET" && url.pathname === "/") {
      return new Response("Telegram bot Worker is running. Open /setup?secret=YOUR_SETUP_SECRET once to set webhook.");
    }

    if (request.method === "GET" && url.pathname === "/setup") {
      return setupWebhook(request, env);
    }

    if (request.method === "POST" && url.pathname === "/webhook") {
      if (env.WEBHOOK_SECRET) {
        const got = request.headers.get("X-Telegram-Bot-Api-Secret-Token") || "";
        if (got !== env.WEBHOOK_SECRET) return json({ ok: false, error: "bad secret" }, 403);
      }
      const update = await request.json();
      ctx.waitUntil(handleUpdate(update, env));
      return json({ ok: true });
    }

    return new Response("Not found", { status: 404 });
  },
};

async function setupWebhook(request, env) {
  const url = new URL(request.url);
  if (!env.BOT_TOKEN) return new Response("BOT_TOKEN secret is missing", { status: 500 });
  if (!env.SETUP_SECRET || url.searchParams.get("secret") !== env.SETUP_SECRET) {
    return new Response("Bad setup secret", { status: 403 });
  }

  const webhookUrl = `${url.origin}/webhook`;
  const payload = {
    url: webhookUrl,
    allowed_updates: ["message", "callback_query", "pre_checkout_query"],
  };
  if (env.WEBHOOK_SECRET) payload.secret_token = env.WEBHOOK_SECRET;

  const result = await tg(env, "setWebhook", payload);
  return json({ webhookUrl, result });
}

async function handleUpdate(update, env) {
  try {
    if (update.message) return handleMessage(update.message, env);
    if (update.callback_query) return handleCallback(update.callback_query, env);
    if (update.pre_checkout_query) return tg(env, "answerPreCheckoutQuery", {
      pre_checkout_query_id: update.pre_checkout_query.id,
      ok: true,
    });
  } catch (err) {
    console.error(err);
  }
}

async function handleMessage(message, env) {
  const chatId = message.chat?.id;
  if (!chatId) return;

  if (message.successful_payment) {
    return handleSuccessfulPayment(message, env);
  }

  const text = (message.text || "").trim();
  if (text === "/id") {
    return sendMessage(env, chatId, `Ваш Telegram ID: <code>${message.from?.id || "unknown"}</code>`);
  }
  if (text === "/help") return sendMessage(env, chatId, helpText(), mainKeyboard());
  if (text === "/terms") return sendMessage(env, chatId, termsText(), mainKeyboard());
  if (text === "/my") {
    return sendMessage(env, chatId, "🎟 В этой Cloudflare-версии история подписок без базы данных не хранится. После оплаты бот сразу отправляет ссылку доступа.", mainKeyboard());
  }
  return sendMessage(env, chatId, mainMenuText(), mainKeyboard());
}

async function handleCallback(call, env) {
  const data = call.data || "";
  const chatId = call.message?.chat?.id;
  const messageId = call.message?.message_id;
  await tg(env, "answerCallbackQuery", { callback_query_id: call.id });
  if (!chatId) return;

  if (data === "back:main") return editOrSend(env, chatId, messageId, mainMenuText(), mainKeyboard());
  if (data === "help") return editOrSend(env, chatId, messageId, helpText(), mainKeyboard());
  if (data === "my") return editOrSend(env, chatId, messageId, "🎟 После оплаты бот сразу отправляет ссылку доступа. История подписок в этой версии не хранится.", mainKeyboard());
  if (data === "buy") return editOrSend(env, chatId, messageId, chooseCountryText(), countriesKeyboard());

  if (data.startsWith("country:")) {
    const [, country] = data.split(":");
    return editOrSend(env, chatId, messageId, chooseCategoryText(country), categoriesKeyboard(country));
  }

  if (data.startsWith("category:")) {
    const [, country, category] = data.split(":");
    return editOrSend(env, chatId, messageId, chooseTierText(country, category), tiersKeyboard(country, category));
  }

  if (data.startsWith("tier:")) {
    const [, country, category, tier] = data.split(":");
    return editOrSend(env, chatId, messageId, choosePaymentText(country, category, tier), paymentKeyboard(country, category, tier));
  }

  if (data.startsWith("pay:")) {
    const [, country, category, tier, method] = data.split(":");
    if (method !== "stars") {
      return sendMessage(env, chatId, "Пока в Cloudflare-версии включена только оплата Telegram Stars.");
    }
    return sendStarsInvoice(env, chatId, country, category, tier);
  }
}

async function sendStarsInvoice(env, chatId, countryCode, categoryCode, tierCode) {
  const tier = getTier(tierCode);
  const title = orderTitle(countryCode, categoryCode, tierCode).slice(0, 32);
  const payload = `stars|${countryCode}|${categoryCode}|${tierCode}|${Date.now()}`;
  return tg(env, "sendInvoice", {
    chat_id: chatId,
    title,
    description: `Доступ на 30 дней: ${orderTitle(countryCode, categoryCode, tierCode)}`,
    payload,
    currency: "XTR",
    provider_token: "",
    prices: [{ label: tier[2], amount: tier[3] }],
  });
}

async function handleSuccessfulPayment(message, env) {
  const chatId = message.chat.id;
  const payload = message.successful_payment.invoice_payload || "";
  const parts = payload.split("|");
  if (parts.length < 4 || parts[0] !== "stars") {
    return sendMessage(env, chatId, "✅ Оплата получена, но payload неизвестен. Напишите администратору.");
  }
  const [, country, category, tier] = parts;
  const link = await issueAccessLink(env, country, category, tier);
  let text = `✅ <b>Оплата получена. Подписка активирована.</b>\n\n${escapeHtml(orderTitle(country, category, tier))}\nСрок: <b>30 дней</b>`;
  if (link) text += `\n\n🔗 Канал: ${escapeHtml(link)}`;
  else text += "\n\n🔗 Не удалось создать ссылку. Проверьте, что бот добавлен админом в канал и имеет право приглашать пользователей.";
  return sendMessage(env, chatId, text, mainKeyboard());
}

async function issueAccessLink(env, country, category, tier) {
  const keys = tier === "test"
    ? ["test", `${country}:${category}:${tier}`, `${country}:${category}`, country]
    : [`${country}:${category}:${tier}`, `${country}:${category}`, country];
  let record = null;
  for (const key of keys) {
    if (CHANNELS[key]) { record = CHANNELS[key]; break; }
  }
  if (!record) return null;
  if (record.invite_link || record.link) return record.invite_link || record.link;
  if (!record.chat_id) return null;
  const expire = Math.floor(Date.now() / 1000) + 24 * 60 * 60;
  const result = await tg(env, "createChatInviteLink", {
    chat_id: record.chat_id,
    name: `cf-${Date.now()}`.slice(0, 32),
    expire_date: expire,
    member_limit: 1,
  });
  return result?.ok ? result.result.invite_link : null;
}

function mainKeyboard() {
  return { inline_keyboard: [
    [{ text: "🛒 Купить", callback_data: "buy" }, { text: "🎟 Мои подписки", callback_data: "my" }],
    [{ text: "ℹ️ Помощь", callback_data: "help" }],
  ]};
}

function countriesKeyboard() {
  const rows = [];
  for (let i = 0; i < COUNTRIES.length; i += 2) {
    rows.push(COUNTRIES.slice(i, i + 2).map(c => ({ text: `${c[1]} ${c[2]}`, callback_data: `country:${c[0]}` })));
  }
  rows.push([{ text: "⬅️ Назад", callback_data: "back:main" }]);
  return { inline_keyboard: rows };
}

function categoriesKeyboard(country) {
  const rows = [];
  for (let i = 0; i < CATEGORIES.length; i += 2) {
    rows.push(CATEGORIES.slice(i, i + 2).map(c => ({ text: `${c[1]} ${c[2]}`, callback_data: `category:${country}:${c[0]}` })));
  }
  rows.push([{ text: "⬅️ Назад", callback_data: "buy" }]);
  return { inline_keyboard: rows };
}

function tiersKeyboard(country, category) {
  const rows = TIERS.map(t => [{ text: `${t[1]} ${t[2]} (${t[3]} ⭐)`, callback_data: `tier:${country}:${category}:${t[0]}` }]);
  rows.push([{ text: "⬅️ Назад", callback_data: `country:${country}` }]);
  return { inline_keyboard: rows };
}

function paymentKeyboard(country, category, tier) {
  return { inline_keyboard: [
    [{ text: "⭐ Telegram Stars", callback_data: `pay:${country}:${category}:${tier}:stars` }],
    [{ text: "⬅️ Назад", callback_data: `category:${country}:${category}` }],
  ]};
}

function mainMenuText() {
  const countries = COUNTRIES.map(c => `${c[1]} ${c[2]}`).join(" · ");
  const categories = CATEGORIES.map(c => `• ${c[1]} <b>${escapeHtml(c[2])}</b> — ${escapeHtml(c[4])}`).join("\n");
  const tiers = TIERS.map(t => `• ${t[1]} <b>${t[2]}</b> — ${escapeHtml(t[4])} (${t[3]} ⭐)`).join("\n");
  return `🌟 <b>Добро пожаловать в VIP Premium News Shop!</b>\n\n🔥 Доступ к новостным каналам по странам:\n${countries}\n\n🗂 <b>Категории:</b>\n${categories}\n\n⭐ <b>Подписки на 30 дней:</b>\n${tiers}\n\n👇 Нажмите «Купить».`;
}

function chooseCountryText() {
  return "<b>Выберите страну:</b>";
}

function chooseCategoryText(country) {
  return `${countryLabel(country)}\n\n<b>Выберите категорию:</b>`;
}

function chooseTierText(country, category) {
  return `${countryLabel(country)} · ${categoryLabel(category)}\n\n<b>Выберите тариф:</b>`;
}

function choosePaymentText(country, category, tier) {
  const t = getTier(tier);
  return `🧾 <b>Заказ</b>\n${escapeHtml(orderTitle(country, category, tier))}\n\nЦена: <b>${t[3]} ⭐</b>\nСрок доступа: <b>30 дней</b>\n\n💳 Выберите способ оплаты:`;
}

function helpText() {
  return "ℹ️ <b>Помощь</b>\n\n1. Нажмите «Купить».\n2. Выберите страну, категорию и тариф.\n3. Оплатите через Telegram Stars.\n4. Бот отправит одноразовую ссылку в канал.\n\n/start — главное меню\n/id — ваш Telegram ID\n/terms — условия";
}

function termsText() {
  return "📄 <b>Условия</b>\n\nПодписка даёт цифровой доступ к выбранному новостному каналу на 30 дней. Доступ выдаётся после успешного платежа.";
}

function countryLabel(code) {
  const c = COUNTRIES.find(x => x[0] === code);
  return c ? `${c[1]} ${c[2]}` : code;
}

function categoryLabel(code) {
  const c = CATEGORIES.find(x => x[0] === code);
  return c ? `${c[1]} ${c[2]}` : code;
}

function getTier(code) {
  return TIERS.find(x => x[0] === code) || TIERS[0];
}

function orderTitle(country, category, tier) {
  const t = getTier(tier);
  return `${countryLabel(country)} · ${categoryLabel(category)} · ${t[2]}`;
}

async function editOrSend(env, chatId, messageId, text, replyMarkup) {
  if (messageId) {
    const result = await tg(env, "editMessageText", {
      chat_id: chatId,
      message_id: messageId,
      text,
      parse_mode: "HTML",
      reply_markup: replyMarkup,
    });
    if (result?.ok) return result;
  }
  return sendMessage(env, chatId, text, replyMarkup);
}

async function sendMessage(env, chatId, text, replyMarkup) {
  return tg(env, "sendMessage", {
    chat_id: chatId,
    text,
    parse_mode: "HTML",
    disable_web_page_preview: true,
    reply_markup: replyMarkup,
  });
}

async function tg(env, method, payload) {
  const token = env.BOT_TOKEN;
  if (!token) throw new Error("BOT_TOKEN is missing");
  const res = await fetch(`https://api.telegram.org/bot${token}/${method}`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(payload),
  });
  const data = await res.json();
  if (!data.ok) console.error(method, data);
  return data;
}

function escapeHtml(value) {
  return String(value)
    .replaceAll("&", "&amp;")
    .replaceAll("<", "&lt;")
    .replaceAll(">", "&gt;")
    .replaceAll('"', "&quot;");
}

function json(data, status = 200) {
  return new Response(JSON.stringify(data, null, 2), {
    status,
    headers: { "Content-Type": "application/json; charset=utf-8" },
  });
}
