# Administrator setup

Catalyst opens one dashboard per account. On an existing database, resolve any users with multiple role assignments before applying V10.

From an interactive terminal with JDK 23 and Maven, set `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER`, and `DB_PASSWORD` in the environment or the local `.env` file. Build the project and apply the Flyway migrations.

```powershell
mvn package dependency:build-classpath '-Dmdep.outputFile=target/admin-classpath.txt'
$adminClasspath = (Get-Content target/admin-classpath.txt -Raw).Trim()
java -cp "target/classes;$adminClasspath" org.catalyst.DatabaseMigrationRunner
```

If the database needs its first administrator, run the bootstrap command once. It prompts for the initial password without echoing it.

```powershell
java -cp "target/classes;$adminClasspath" org.catalyst.service.BootstrapAdministrator
```

Sign in to open Administration. In **Accounts**, select **New staff account** to provision Donation Officers, Volunteer Coordinators, Event Organizers, Beneficiary Officers, and additional Administrators. Public sign-up creates donor and volunteer accounts.
