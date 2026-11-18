install postgres in docker: 
docker run --name app-pg -e POSTGRES_USER=app_user -e POSTGRES_PASSWORD=secret  -e POSTGRES_DB=app_db -p 5432:5432 -d postgres:16

run the app for the first time to migrate the database schema :
.\mvnw.cmd spring-boot:run

verify tables in postgres / connet to postgres thruw docker : 
docker exec -it app-pg psql -U app_user -d app_db
