# Telegram bot для Cloudflare Workers

Это упрощённая Cloudflare Workers-версия Telegram-бота.

Что работает:
- webhook-бот без постоянного сервера;
- меню /start;
- выбор страны, категории и тарифа;
- Telegram Stars invoice;
- после успешной оплаты бот создаёт одноразовую invite-ссылку в канал.

Что не перенесено из Python-версии:
- SQLite база и история подписок;
- aiogram/Telethon;
- YooMoney/CryptoBot;
- автопостинг новостей;
- админ-панель.

## Как загрузить через GitHub + Cloudflare

1. Создай новый GitHub-репозиторий.
2. Загрузи туда содержимое этой папки, не zip-файл.
3. Зайди в Cloudflare Dashboard.
4. Workers & Pages → Create → Import a repository.
5. Выбери репозиторий.
6. Framework preset: None.
7. Build command оставь пустым или `npm install`.
8. Deploy command: `npx wrangler deploy`.
9. Добавь переменные/секреты:
   - BOT_TOKEN — токен от BotFather, Secret
   - WEBHOOK_SECRET — любая длинная строка, Secret
   - SETUP_SECRET — любая длинная строка, Secret
   - BOT_USERNAME — имя бота без @, обычная переменная

После деплоя открой в браузере:

https://АДРЕС-ТВОЕГО-WORKER/setup?secret=ТВОЙ_SETUP_SECRET

Должен быть ответ JSON с `ok: true`.

## Важно для каналов

Бот должен быть администратором в каждом Telegram-канале и иметь право создавать пригласительные ссылки.
