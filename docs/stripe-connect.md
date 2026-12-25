# Stripe Connect連携（自分のテストアカウント）

2026-12-25時点のStripe公式ドキュメントを参照して構成しています。

- [Stripe Checkout](https://docs.stripe.com/payments/checkout)
- [Destination charges](https://docs.stripe.com/connect/destination-charges?platform=web&ui=stripe-hosted)
- [Accounts v1 controller properties](https://docs.stripe.com/connect/migrate-to-controller-properties)
- [Stripe-hosted onboarding](https://docs.stripe.com/connect/hosted-onboarding)
- [Webhookと署名検証](https://docs.stripe.com/webhooks)
- [テストカード](https://docs.stripe.com/testing)
- [Connectのテスト](https://docs.stripe.com/connect/testing)
- [通貨の最小単位](https://docs.stripe.com/currencies)

## 1. 自分のStripeアカウント

1. https://dashboard.stripe.com/ にアクセスし、ご自身のアカウントでログインします。
2. Sandbox（テスト環境）を選択。Connectを利用するプラットフォームとして設定し、マーケットプレイスのプロフィールや必要な同意を完了してください。
3. この教材では日本国内のプラットフォームとJPの出品者、JPY、カード決済を想定します。Connectが利用可能かはDashboardで確認してください。
4. テスト秘密鍵（sk_test_ で始まるもの）を取得し、ローカルの.envの STRIPE_SECRET_KEY に設定します。**秘密鍵をGitHub・Slack・ChatGPTに貼らないこと。** CheckoutはStripeホスト画面なので公開鍵は不要です。

このアプリが作るConnected AccountはAccounts v1のcontroller propertiesでExpress Dashboard型に設定します。出品者の本人確認情報・口座情報を販売アプリに直接保存せず、Stripe-hosted onboardingで収集します。実際の個人情報や銀行口座ではなく、Sandbox用テスト情報を使ってください。

## 2. Stripe CLIでWebhookをローカルへ転送

Mac（Homebrew）:
```bash
brew install stripe/stripe-cli/stripe
stripe login
stripe listen --events checkout.session.completed,checkout.session.expired --forward-to http://localhost:8080/orders/stripe-webhook
```

その他OSは [Stripe CLIインストール](https://docs.stripe.com/cli/install) を参照してください。

CLIで選択したアカウント・Sandboxと秘密鍵のアカウントが同一であることを確認してください。
listenコマンドが表示する whsec_ 署名キーを STRIPE_WEBHOOK_SECRET に設定します（Dashboardの別のWebhook署名キーと混同しないこと）。CLIを起動したまま、別ターミナルで .env を読み込んでアプリを再起動します。

```bash
set -a
source .env
set +a
./gradlew bootRun
```

APP_BASE_URL は http://localhost:8080 などブラウザからアクセスできるURLにしてください。キーが揃わない場合、アプリは起動しますが決済機能は利用できません。sk_live_ は拒否します。外部公開や実資金の処理は教材対象外です。

## 3. 出品者のConnect連携

1. seller@example.test でログイン（demoパスワード）または架空ユーザーを登録。
2. マイページ → Stripe Connect連携 → Stripeの連携画面へ。
3. StripeのSandbox用情報でオンボーディングを完了。
4. アプリへ戻ったら「連携状況を再確認」。details_submitted、charges_enabled、payouts_enabled、transfers capability が利用可能状態になっていることをAPIで確認します。
5. 準備済みと表示されたら、購入者が対象商品の決済を開始できます。設定が不十分ならStripe画面で要件を確認してください。

return URLに戻ったこと自体は本人確認完了を意味しません。期限切れのAccount Linkは同じ画面のPOSTボタンから再生成できます。テスト環境やプラットフォームを途中で切り替えないでください。別Sandboxで試すときは別の学習用DBを使用してください。

## 4. 購入者として支払・分配をテスト

1. sellerで出品した1,500円の商品を用意。
2. sellerからログアウトし、buyer@example.testでログイン。
3. 商品詳細で購入を選択するとStripe-hosted Checkoutに移動。
4. 以下の公式テストカードを入力します（実カードは入力しない）。

| 項目 | 値 |
| --- | --- |
| カード番号 | 4242 4242 4242 4242 |
| 有効期限 | 未来の日付 |
| CVC | 任意の3桁 |

5. 成功後、アプリの注文詳細で「購入済」になることを確認。画面表示が「決済待ち」のままの場合はWebhookのCLIログを確認し、決済状態を再確認ボタンを使用します。
6. DashboardのSandboxでCheckout、PaymentIntent、Application fee、Connected Accountに対するTransfer/残高を確認。
7. 出品者で発送、購入者で受取確認、評価を実施。

### 分配例（教材の仮定）

| 項目 | テスト金額 |
| --- | ---: |
| 購入額 | 1,500円 |
| アプリの販売手数料（10%） | 150円 |
| 出品者への分配 | 1,350円 |

Destination chargesのためStripeの決済手数料はプラットフォーム側に別途計上されます。150円はプラットフォームの純利益ではありません。Connected AccountへのTransferと銀行口座へのPayoutは別の処理であり、Sandbox内の残高は実資金ではありません。

## 5. 障害時の扱い

- Webhookは署名検証されたcheckout.session.completed / expiredのみ処理。実際のSession・PaymentIntentをAPIから読み直し、注文キー、金額、通貨、送金先、手数料を検証します。
- 購入処理がタイムアウトした場合、購入履歴の該当注文から決済を再開します。同じUUIDを冪等キーにして別決済の重複発行を防ぎます。
- キャンセルを選ぶとStripe側のSessionを失効させてからDB上の在庫を戻します。決済済みの注文はキャンセルできません。
- Sessionが自動失効したときもWebhookまたは状態再確認で在庫が戻ります。CLI停止中は同期ボタンで照合できます。
- 未保存Sessionの再試行期限（23時間）を超えた場合は、Dashboardの注文キーで照合し、講師と復旧を判断してください。
- 他のStripeアカウントのキー、CLIの別の署名キー、実決済キーは使用しないでください。

## 6. Cloudinary（任意）

自分のCloudinaryアカウントからCLOUDINARY_CLOUD_NAME、CLOUDINARY_API_KEY、CLOUDINARY_API_SECRETを.envへ設定します。再起動後、5MB以下・縦横4096px以下のJPEG/PNGで画像アップロードを確認してください。未設定なら画像なしで出品できます。

## 7. 本番運用に向けた要追加設計

返金（reverse_transfer、refund_application_feeを含む）、異議申立・返金時の出品者残高の回収、取引停止・不正・本人確認・出品禁止物の審査、税・手数料の表示、特商法等の法令・規約確認、データ保護、決済監査・障害復旧を別途設計し、専門家とStripeへ確認すること。現在の教材はライブモードに対応しません。
