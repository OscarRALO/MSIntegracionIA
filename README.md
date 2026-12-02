# Módulo Inteligente de Gestión de Recordatorios de Pago (IA + Microservicios + Telegram)

Plataforma basada en microservicios con **Java 21**, **Spring Boot 3.4**, **PostgreSQL**, **Google Gemini AI**, **Telegram Bot API**, **Thymeleaf** y **Docker Compose**.

## Arquitectura de Microservicios

| Servicio | Puerto | Base de Datos | Responsabilidad |
| --- | --- | --- | --- |
| `web-dashboard-service` | `8080` | - | Interfaz web Thymeleaf para CRUD, monitoreo, reglas y simulador Telegram |
| `debtor-service` | `8081` | `debtor_db` | CRUD de clientes deudores, obligaciones de pago, prórrogas y pagos |
| `ai-service` | `8082` | `ai_db` | Integración con Gemini AI (mensajes personalizados, análisis de riesgo e intenciones) |
| `notification-tracking-service` | `8083` | `tracking_db` | Trazabilidad de envíos, respuestas recibidas, errores e intenciones |
| `telegram-service` | `8084` | `telegram_db` | Bot bidireccional de Telegram (long polling, comandos y lenguaje natural) |
| `reminder-service` | `8085` | `reminder_db` | Reglas de automatización y motor programado de recordatorios |

## Configuración

1. Copia `.env.example` a `.env` y completa tus credenciales:
   ```bash
   cp .env.example .env
   ```
   - `GEMINI_API_KEY`: clave de Google AI Studio (`https://aistudio.google.com/apikey`). Si se deja vacía, `ai-service` opera con reglas locales de respaldo.
   - `TELEGRAM_BOT_TOKEN` y `TELEGRAM_BOT_USERNAME`: token creado con `@BotFather` en Telegram. Si se deja vacío, puedes probar todo el flujo usando el **Simulador de Bot Telegram** en `/tracking`.

## Ejecución con Docker

1. Compila los JARs de los 6 microservicios:
   ```bash
   mvn clean package -DskipTests
   ```
2. Levanta PostgreSQL y todos los microservicios:
   ```bash
   docker compose up --build -d
   ```
3. Abre el dashboard en tu navegador:
   - [http://localhost:8080](http://localhost:8080)

## Flujo de Uso Recomendado

1. **Clientes y Obligaciones (`/debtors`)**:
   - Con `APP_SEED_ENABLED=true`, el servicio carga 8 clientes ficticios (`PAY-1001` a `PAY-1008`) y 3 obligaciones de demostración por cliente. Los pagos incluyen fechas que permiten distinguir puntualidad y atrasos.
   - Cada cliente tiene un código `linkCode` (`PAY-...`) para vincular su chat de Telegram.
2. **Vinculación en Telegram**:
   - Desde Telegram real o desde el simulador en `/tracking`, el cliente envía `/vincular PAY-1001`.
   - También puede usar `/estado`, `/pagar <ID>`, `/prorroga <ID> <DIAS>` o escribir en lenguaje natural (ej. *"Ya pagué mi cuota"* o *"Necesito 4 días más"*).
3. **Recordatorios y Reglas (`/reminders`)**:
   - El motor sincroniza las obligaciones automáticamente. Aplica una estrategia de frecuencia baja (1 aviso), media (hasta 3) o alta (hasta 4) y programa los envíos en hora de Lima.
   - Los avisos se envían por Telegram cuando llega su fecha y hora. El motor recalcula los avisos pendientes al aprobar una prórroga y los cierra al registrar un pago. Revisa la estrategia aplicada en `/reminders` y los envíos en `/tracking`.
   - **Sincronizar con Obligaciones** y **Despachar Vencidos Ahora** permiten ejecutar esos procesos de inmediato desde el panel.

## Pruebas Automatizadas

```bash
mvn test
```
# MSIntegracionIA
