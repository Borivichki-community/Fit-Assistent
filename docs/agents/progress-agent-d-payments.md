# Агент Д (продажа планов и подписка тренера) — прогресс

Ветка `claude/agent-e-payments-53896c`. Ничего не влито, боевой сервер не тронут.

## Сделано
- Исследование: `docs/planning/payments-research-2026-12-11.md` (рекомендация ЮKassa для пользователей в России;
  решение за владельцем).
- Сервер, коммит d546bfca: changeset 012 (payment_orders, coach_subscriptions, outbox_messages),
  CoachPaymentService, StubPaymentGateway (только при `recipe.payments.stub-enabled=true`), RPC оплаты,
  SubscriptionRenewalJob. Юнит-тесты зелёные; интеграционные пропущены: Docker не был запущен.
- Телефон, коммит 6eaedce2: домен, PaymentLauncher + TestPaymentLauncher, AndroidPaymentRemoteDataSource,
  PaymentRepositoryImpl, фича KoTEA presentation/payments, DI (paymentModule, androidPaymentModule),
  тесты PaymentFeatureTest (7 шт.).

## В работе
- Экран оплаты Compose (PaymentRoute/PaymentScreen), маршрут навигации, кнопки входа: подписка на странице
  тренера, «Купить» у платного плана, цена плана у тренера.

## Следующий шаг
- Экран + навигация, затем полный прогон тестов `:mobile:shared:testAndroidHostTest :mobile:androidApp:testDebugUnitTest`,
  обновить STATE.md, отчёт.
