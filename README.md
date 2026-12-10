# International Trucks Configurator POC — AEMaaCS (`IntlConfigPocAEM`)

AEM as a Cloud Service (AEMaaCS) multi-module Maven prototype backing the headless International Trucks Configurator (`IntlConfigPocReact`).

## Modules

| Module | Purpose |
| :--- | :--- |
| `core` | `ConfiguratorConfigService` (OSGi), `TruckConfiguratorModel` (Sling Model + Jackson Exporter), `TruckConfiguratorBootstrapServlet` (`.bootstrap.json`), and JUnit 5 / AEM Mock unit tests |
| `ui.apps.structure` | Repository structure package (`/apps/intl-config`, `/apps/intl-config-packages`) |
| `ui.apps` | Embeddable `truck-configurator` HTL component, Touch UI dialog, and clientlib stub |
| `ui.config` | OSGi configs for `ConfiguratorConfigServiceImpl` and `CORSPolicyImpl` (allowing `localhost` and Vercel origins to call GraphQL Persisted Queries) |
| `ui.content` | `/conf/international-trucks` with 4 Content Fragment Models (`truck-series`, `feature-group`, `config-section`, `config-option`), GraphQL Endpoint, Persisted Query `getTruckSeriesByCode`, and MV Series sample Content Fragments |
| `all` | Cloud Manager container package with `aemanalyser-maven-plugin` validation |
| `dispatcher` | AEMaaCS Dispatcher rules allowing & caching `GET /graphql/execute.json/international-trucks/*` |

## Build & Deploy

Requires Java 11+ (tested with OpenJDK 11 / 21) and Maven 3.9+.

```bash
# Compile, run unit tests, package, and run AEM Analyser
mvn clean install

# Deploy all-in-one container package to local AEMaaCS SDK (localhost:4502)
mvn clean install -PautoInstallSinglePackage
```

## Key Local AEM URLs (after deploy)

- **CFM Models**: `http://localhost:4502/libs/dam/cfm/models/console/content/models.html/conf/international-trucks`
- **Content Fragments**: `http://localhost:4502/assets.html/content/dam/international-trucks`
- **GraphQL Endpoint**: `http://localhost:4502/content/cq:graphql/international-trucks/endpoint.json`
- **Persisted Query**: `http://localhost:4502/graphql/execute.json/international-trucks/getTruckSeriesByCode;seriesCode=mv-series`
