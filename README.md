# フリマ・マッチングアプリ（後期審査会・上級サンプル）

Java / Spring Bootで実務に近いマーケットプレイスの開発を学ぶための教材。従来の Spring MVC + Thymeleaf + PostgreSQL の構成と、出品・売買・お気に入り・質問・評価・管理機能を維持し、取引状態、認証・認可、決済連携、DBマイグレーション、CIを追加した版です。

**このアプリはStripe Sandbox専用です。実際の売上・送金・本人確認を行わないでください。** 認証があることだけで本番運用可能になるわけではありません。

## 1. 構成

| 項目 | 技術 |
| --- | --- |
| Java | 21 LTS |
| ビルド | Gradle Wrapper 8.14.3（Groovy DSL） |
| Backend | Spring Boot 3.5.16 / Spring MVC / Spring Data JPA |
| Security | Spring Security 6 / BCrypt / CSRF / メソッド認可 |
| 入力検証 | Jakarta Bean Validation / DTO / Service業務ルール |
| UI | Thymeleaf、HTML、CSS |
| DB | PostgreSQL 17（既存のローカルPostgreSQLでも可） / Flyway |
| Payment | Stripe Java SDK 35.0.0 / Checkout Sessions / Connect / Webhook |
| 画像 | Cloudinary Java HTTP5 SDK 2.6.0（任意） |
| 通知 | DBに永続化するアプリ内通知（旧LINE Notifyから移行） |
| 開発・検証 | Docker Compose（任意のDB環境）、JUnit 5、Mockito、MockMvc、GitHub Actions |

```mermaid
flowchart LR
    B[Browser / Thymeleaf] --> C[Controller / DTO]
    C --> S[Service]
    S --> T[Transactional Service]
    T --> R[Repository]
    R --> DB[(PostgreSQL + Flyway)]
    S --> ST[Stripe Checkout / Connect]
    ST --> WH[署名付き Webhook]
    WH --> S
    S --> IMG[Cloudinary]
```

既存のMVCレイヤーに、決済用の短いDBトランザクションを担当するServiceと外部APIクライアントを分離しています。全てをREST APIやSPAに作り直す必要はありません。

## 2. 機能

- 会員登録・ログイン・ログアウト／USER・ADMIN権限
- 出品、画像（任意）、編集、取り下げ（過去の履歴は保持）、カテゴリ・キーワード・ページング
- お気に入り、商品ページの公開質問・回答、出品者通報、アプリ内通知
- 出品者のStripe Connectオンボーディング・利用可否確認
- 在庫確保、Checkoutテスト決済、決済待ちの再開・状態同期・キャンセル
- 購入履歴、販売履歴、発送、購入者の受取確認、受取後の評価
- 管理者の商品・ユーザー管理、停止・解除、通報確認、期間別統計・CSV
- DBマイグレーション（起動時に記録を削除しない）

商品画像はCloudinary未設定でも省略して出品できます。旧LINE Notifyは2025年3月31日サービス終了のためアプリ内通知に移行しました。

## 3. 起動手順

Java 21、PostgreSQL（またはDocker Compose）を準備してください。初回Gradle・依存取得にはネット接続が必要です。

### macOS / Linux

```bash
git clone https://github.com/yoshiayu/flea-market-matching-app-kouki.git
cd flea-market-matching-app-kouki
cp .env.example .env
```

.envの DB_PASSWORD と DEMO_PASSWORD に自分で決めた別々の学習用パスワードを設定します（シェルで読み込むため、空白や特殊文字を含む値は適切にクォート）。.envはGit管理対象外です。Stripe・Cloudinaryは最初は空欄で構いません。

**DockerでDBを使う場合**

```bash
docker compose up -d postgres
```

既にローカルPostgreSQLが5432を使用している場合は、Dockerを起動せず以下の手順で新規DBを用意するか、Composeのホスト側ポートとDB_URLを変更します。

**ローカルPostgreSQLを使う場合**

管理ユーザーで下記を個別に実行してください（パスワードは.envと同じ値）。

```sql
CREATE ROLE flea_app WITH LOGIN PASSWORD '自分で決めたDBパスワード';
CREATE DATABASE fleamarket_kouki_db OWNER flea_app;
```

旧版の fleamarketdb は使用しません。Flywayの新規スキーマであり、旧データの自動移行は対象外です。

```bash
set -a
source .env
set +a
./gradlew bootRun
```

Windows PowerShellの場合、.envの値を環境変数に設定してから起動します（例：`$env:DB_PASSWORD = '自分の値'`、`$env:SPRING_PROFILES_ACTIVE = 'demo'`、`$env:DEMO_PASSWORD = '自分の値'`、その他必要なキー）。

```powershell
.\gradlew.bat bootRun
```

ブラウザで http://localhost:8080 を開いてください。アプリは既定で127.0.0.1にだけバインドします。
他教材と同時起動する場合、SERVER_PORTとAPP_BASE_URL、Stripe CLIの転送先を同じ新ポートに変更してください。

### Demoプロファイル（任意）

| ログインメール | 役割 |
| --- | --- |
| seller@example.test | 出品者 |
| buyer@example.test | 購入者 |
| admin@example.test | 管理者 |

全ユーザーの初期パスワードは自分で設定した DEMO_PASSWORD（12文字以上、UTF-8で72バイト以内）です。BCryptで保存し、再起動時に既存ユーザーや商品を更新・削除しません。
demoを使わない場合は会員登録からUSERを作成できます。管理者の公開登録は用意しません。

## 4. Stripe決済と出品者送金

[Stripeセットアップ手順](docs/stripe-connect.md) を必ず読んでください。

Stripe Sandboxを開き、プラットフォームアカウントのConnect設定を行い、Stripe CLIの署名キーと同じSandboxのテスト秘密鍵を環境変数に設定します。出品者がアプリのマイページでConnectオンボーディングを完了し、購入者がCheckout画面でテストカードを使用します。

```mermaid
sequenceDiagram
    participant B as 購入者
    participant A as Spring Boot
    participant D as PostgreSQL
    participant S as Stripe
    B->>A: POST 購入要求
    A->>S: 出品者のConnect利用状態確認
    A->>D: 商品行ロック＋注文作成（決済待ち）
    D-->>A: コミット
    A->>S: 冪等キー付きCheckout Session作成
    S-->>A: Session IDとURL
    A->>D: 注文とSession IDを照合・保存
    A-->>B: Stripe Checkoutへリダイレクト
    B->>S: テスト決済
    S->>A: 署名付き checkout.session.completed
    A->>S: SessionとPaymentIntent再取得
    A->>D: 注文・価格・通貨・送金先・手数料照合、状態確定
    B->>A: GET 注文状態表示
```

### 取引状態

```mermaid
stateDiagram-v2
    [*] --> Pending: 在庫確保
    Pending --> Paid: Stripe支払成功
    Pending --> Cancelled: Stripe Session失効
    Paid --> Shipped: 出品者が発送
    Shipped --> Received: 購入者が受取確認
    Received --> [*]: 評価可能
```

注文とStripe Session/PIの対応を個別に保持し、完了画面のGETだけでは状態を変更しません。再送Webhookを処理しても二重通知・二重販売にならないよう状態遷移を制御します。
価格はJPYの整数、テストの販売手数料は10%（1円未満切り捨て）です。実際のStripe手数料や税・返金は別項目です。
Destination chargesは決済時に出品者のStripe残高へ分配する方式であり、受取確認までの資金留保やエスクローではありません。

## 5. 検証・開発

```bash
./gradlew test
# PostgreSQL起動・DB環境変数設定、Stripeキー未設定で統合テストも実行
RUN_DB_TESTS=true ./gradlew test
./gradlew bootJar
```

Windowsは `.\gradlew.bat` を使用し、`$env:RUN_DB_TESTS = 'true'` で統合テストを有効にします。

GitHub ActionsではPostgreSQLサービスを起動しテスト・ビルドを実行するCI設定を用意しています。Stripe固有のSandbox決済とCloudinaryアップロードは、自分のアカウントで別途手動テストしてください。

- [Stripe Connectとの接続・テスト](docs/stripe-connect.md)
- [開発課題と本番化条件](docs/development-task.md)
- [手動テストチェックリスト](docs/test-checklist.md)

## 6. 重要な制約

この構成は上級の実務志向教材です。実運用を保証するものではありません。実資金の処理・本番公開は禁止しています。アカウントの本人確認はStripeのホスト画面へ委譲し、テスト秘密鍵以外をアプリで拒否します。返金・異議申立・税・利用規約・本人確認の運用・公開環境のメール検証/パスワード再設定/レート制限・監査・脆弱性検査・バックアップ/復元・障害復旧は追加設計が必要です。
決済API通信の不確実な失敗でSession ID未保存の注文は、同じ注文から23時間以内に再試行します。期間を超えた場合は新しい決済を発行せず、Stripe Dashboardと注文を照合して講師が復旧を判断してください。決済完了後の返金や資金回収は未実装です。
