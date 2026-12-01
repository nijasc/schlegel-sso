# schlegel-sso

A Ktor app with a SvelteKit frontend, served from one JAR on one port
by [ktor-svelte](https://github.com/nijasc/ktor-svelte).

## Develop

```bash
./gradlew svelteDevAll
```

Then open http://localhost:8080. In IntelliJ, run the `bootstrap: Dev` configuration. On Windows, use `gradlew.bat`.

## Check

```bash
./gradlew check svelteCheck
./gradlew svelteRun --script=lint
```

Format with `./gradlew ktlintFormat` and `./gradlew svelteRun --script=format`.

## Build

```bash
./gradlew buildFatJar
java -jar bootstrap/build/libs/schlegel-sso-all.jar
```

## Docker

```bash
docker build -t schlegel-sso .
docker run -p 8080:8080 --env-file .env schlegel-sso
```

## Configuration

The app reads the environment first, then the nearest `.env` file, starting in the working directory. `.env.example`
lists every setting, and `.env` is not committed.

| Setting | Purpose                    |
|---------|----------------------------|
| `PORT`  | HTTP port, 8080 by default |

## Architecture

The backend is hexagonal, in five Gradle modules: the rules sit in the middle and talk to Ktor only through ports and
adapters.

```text
bootstrap/        the only starter: main(), Settings.kt, Wiring.kt and the Ktor setup
api/              routes and DTOs, error handling
app/              use cases
infrastructure/   adapters behind the ports
domain/           entities, value objects, ports and DomainException
frontend/         the SvelteKit app
```

Each module only has the ones it may use on its classpath, so a wrong import does not compile:

| Module           | Holds                                                                                                  | May use         |
|------------------|--------------------------------------------------------------------------------------------------------|-----------------|
| `domain`         | Entities, value objects and their rules, and the ports: interfaces such as `Orders`                    | nothing         |
| `app`            | Use cases, one class each with `operator fun invoke`                                                   | `domain`        |
| `api`            | Routes and `@Serializable` DTOs that call the use cases                                                | `app`, `domain` |
| `infrastructure` | `InMemory implementations of the ports                                                                 | `domain`        |
| `bootstrap`      | `main()`, the settings and `Wiring.kt`, which picks an adapter for every port and builds the use cases | every module    |

Inside each module, code is grouped by feature: each new feature gets a package of its name in every module.

`api` answers each kind of `DomainException` with its status: `Invalid` with 422, `NotFound` with 404, `Conflict` with
409 and `Forbidden` with 403, so the domain never knows about HTTP.

Settings are read once at start by `bootstrap/Settings.kt`, with ktor-svelte's `environment { }`. A missing or wrong
variable stops the app with a list of everything to fix, and `bootstrap` hands each module the settings it needs.

Features never import each other's packages. When one needs something from another, give it a port of its own and let
`Wiring.kt` plug in an adapter that calls the other feature's use case.
`bootstrap/src/test/kotlin/.../ArchitectureTest.kt` checks these rules
with [Konsist](https://docs.konsist.lemonappdev.com) on every `./gradlew check`.

### Add a feature

1. Add the entity and its port to a new package in `domain`, such as `domain/orders`.
2. Add the use cases to the same package in `app`, and the routes and DTOs to the same package in `api`.
3. Implement the port in the same package in `infrastructure`.
4. Build its use cases in `Wiring.kt` and add its routes in `Application.kt`.

Test use cases against the in-memory adapters, and let every adapter of a port pass the same contract test.
`ApplicationTest` drives the whole app through `Wiring.inMemory()`. Modules depend on each other through type-safe
accessors such as `projects.domain`, and on libraries through `gradle/libs.versions.toml`.

Kotlin files sit directly in each module's `src/main/kotlin`, without package folders. The `kotlin-conventions` plugin
in `build-logic` sets the package prefix of each module, such as `domain`, with the `idea-ext` plugin, so IntelliJ
creates new files in the right package. Reload the Gradle project if IntelliJ does not pick it up.

## Releases

[release-please](https://github.com/googleapis/release-please) reads the commit messages on `main` and keeps a release
pull request open. Merging it raises the version in `version.txt`, which `bootstrap/build.gradle.kts` uses, writes
`CHANGELOG.md` and creates the GitHub release. `feat` raises the minor version, `fix` the patch version, and a `!` after
the type marks a breaking change. In the repository settings, under Actions, allow GitHub Actions to create pull
requests. Never edit `version.txt` or `.release-please-manifest.json` by hand.

## Deploy to Railway

The app runs on [Railway](https://railway.com), and its infrastructure is code.

| File                                   | What it does                                                                                                                   |
|----------------------------------------|--------------------------------------------------------------------------------------------------------------------------------|
| `.railway/railway.ts`                  | The Railway project: the `schlegel-sso` service built from the `Dockerfile`, with the health check `/_ktor-svelte/health`      |
| `package.json`                         | Pins `railway`, the SDK that `railway.ts` imports. Railway's CLI and its GitHub Action read it from the project root           |
| `.github/workflows/deploy.yml`         | Builds and deploys with `railway up` on each release that release-please creates, or by hand from the Actions tab              |
| `.github/workflows/railway-config.yml` | Comments a plan on every pull request that changes `.railway/` or `package.json`, and applies exactly that plan when it merges |

### Set it up once

You need Node 22 or newer and the [Railway CLI](https://docs.railway.com/cli) 5.42 or newer.

```bash
npm install --global @railway/cli
railway login
railway init --name schlegel-sso
npm install
railway config plan
railway config apply
railway up --service schlegel-sso
railway domain --service schlegel-sso
```

1. `railway init` creates an empty project and links this folder to it.
2. `npm install` installs the Railway SDK from `package.json`. `railway config` needs it to read `railway.ts`.
3. `railway config plan` shows what will be created, and `railway config apply` creates it: the service.
4. `railway up` builds the `Dockerfile` and deploys the first version, and `railway domain` gives it a public
   `*.up.railway.app` address.
5. For GitHub Actions, create a project token for the `production` environment under Project Settings, Tokens, and save
   it as the `RAILWAY_TOKEN` repository secret under Settings, Secrets and variables, Actions. A project token only
   reaches this project. Do not use an account token there.

### Every day

- Merge to deploy: `deploy.yml` runs on each release that release-please creates.
- Change services, the database, replicas, domains or variables in `.railway/railway.ts`, in a pull request. The plan
  comment shows what changes, and merging applies it. Never change them in the Railway dashboard, because the next apply
  would undo it.
- Set secrets with `railway variables --set` and refer to them with `preserve()` in `railway.ts`.
- Follow the app with `railway logs --service schlegel-sso`.

### When something goes wrong

| Symptom                                          | Cause                                                                                                                                      |
|--------------------------------------------------|--------------------------------------------------------------------------------------------------------------------------------------------|
| The deploy waits and then fails its health check | The app did not answer on `/_ktor-svelte/health`. It listens on the `PORT` that Railway sets, so check `railway logs` for a crash at start |
| `railway config` cannot find the configuration   | Run it from the project root, after `npm install`                                                                                          |
| The plan comment is missing                      | The pull request came from a fork, or `RAILWAY_TOKEN` is not set                                                                           |
| `deploy.yml` fails with an authorization error   | `RAILWAY_TOKEN` is an account token, or belongs to another project or environment                                                          |

## Dependency updates

Dependabot opens one pull request a week for the Gradle dependencies, one for the frontend packages, one for the Railway
SDK in `package.json` and, with GitHub Actions, one for the Actions. When an update changes a frontend library that
ktor-svelte configures, such as Lucide or DaisyUI, the build asks you to run `./gradlew svelteSync`. Check out the pull
request, run it, and commit the generated files.

## Commit messages

Commit messages follow [Conventional Commits](https://www.conventionalcommits.org), such as
`feat(orders): show the total`. `.githooks/commit-msg` rejects any other message. After cloning, turn it on once:

```bash
git config core.hooksPath .githooks
```

## License

MIT, see [LICENSE](LICENSE).
