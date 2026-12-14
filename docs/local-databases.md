# Using locally installed databases

Use this instead of Docker if PostgreSQL and MongoDB are already installed. Create a dedicated
user and database; do not run the application as an administrator.

## PostgreSQL

Open `psql` as an administrator (adjust the version in the path):

```powershell
& "C:\Program Files\PostgreSQL\18\bin\psql.exe" -U postgres
```

```sql
CREATE ROLE healthvision LOGIN;
\password healthvision
CREATE DATABASE healthvision OWNER healthvision;
```

`\password` prompts for the password, so it is not kept in the command history.

## MongoDB

Connect as an administrator with `mongosh` (installed separately, or the shell inside MongoDB Compass):

```javascript
use admin
db.createUser({
  user: "healthvision",
  pwd: passwordPrompt(),
  roles: [{ role: "readWrite", db: "healthvision" }]
})
```

## .env

Set the local ports and the passwords you chose:

```
POSTGRES_PORT=5432
MONGO_PORT=27017
```

The backend integration test still needs Docker, because it starts its own throwaway databases.
