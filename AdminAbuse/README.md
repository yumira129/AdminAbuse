# AdminAbuse - ивент "АДМИН-АБЬЮЗ"
Purpur / Spigot / Paper 1.16.5

## Что нужно поставить один раз
1. JDK 17  ->  https://adoptium.net/temurin/releases/?version=17
   При установке поставь галочку "Set JAVA_HOME variable".
2. Maven   ->  https://maven.apache.org/download.cgi (Binary zip)
   Распакуй, например, в C:\maven и добавь C:\maven\bin в переменную PATH.

Проверка в НОВОМ окне терминала:
   java -version
   mvn -version

## Сборка
Windows: двойной клик по build.bat
Mac/Linux: chmod +x build.sh && ./build.sh
Вручную: mvn clean package

Готовый файл: target/AdminAbuse.jar

## Установка
1. Останови сервер.
2. Скопируй target/AdminAbuse.jar в папку plugins/ на сервере.
3. Запусти сервер.
4. Убедись, что мир называется ровно "spawn" (см. уровни в bukkit.yml / multiverse).

## Команды
/adminabuse start - запустить ивент (только op)
/adminabuse stop  - завершить досрочно (только op)

## Настройки
Меняются в начале файла src/main/java/ru/adminabuse/AdminAbuse.java
(константы WORLD_NAME, SHEEP_COUNT, DURATION_SEC, RADIUS, SPAWN_Y, SPAWN_WINDOW).
После правки пересобери проект.

## Частые ошибки
- "mvn не является внутренней командой" -> PATH не подхватился, перезапусти терминал.
- "Source option ... no longer supported" -> поменяй 16 на 17 в pom.xml.
- "package org.bukkit does not exist" -> нет интернета/прокси, запусти: mvn clean package -U
- Кракозябры в чате -> файл пересохранён не в UTF-8.
