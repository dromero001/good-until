# Good Until

Cambio de divisas en un banco simulado: el cliente pide un precio y durante treinta segundos es suyo, haga lo que haga el mercado. [In English](README.md)

> Proyecto de portafolio. No es un banco. Los clientes, el dinero y los precios del mercado son inventados.

## La pregunta que responde

El cliente ve un precio y dice que sí en el segundo 29. El mensaje llega en el 31, y para entonces el mercado se ha movido. ¿Quién pierde?

Y su gemela malvada: un cliente pide un precio cada segundo, se los guarda todos y solo acepta el que salió bien. Gana siempre él y pierde siempre el
banco. ¿Cómo se cumple una promesa sin que te tomen el pelo?

[Nuestras respuestas](docs/es/DECISIONS.md).

## Pruebas, no promesas

- **El dinero nunca sale de la nada.** 100.000 cambios al azar de ida y vuelta, entre monedas con dos, tres y ningún decimal: nadie acaba nunca con
  más de lo que tenía. Tampoco partiendo un cambio en dos.
- **Decir que sí cincuenta veces a la vez** es un solo cambio.
- **Trescientos cambios cruzados** de un cliente, euros a yenes mientras van yenes a euros: ninguno atasca a otro, y en cada moneda los libros
  suman cero. Sin el orden en que se bloquean los monederos, esta prueba falla.

## Pruébalo

Con Docker:

```
docker compose up --build --detach --wait
```

Abre http://localhost:8090. Empiezas con 1.000 euros inventados.

## Qué hay aquí

| Módulo | |
|---|---|
| `core` | Margen, redondeo y cuánto dura una promesa. Sin dependencias |
| `service` | HTTP y una página; las promesas en Redis, el dinero en PostgreSQL con jOOQ |

Java 21, Spring Boot, PostgreSQL, jOOQ, Flyway, Redis, Spock, Testcontainers. `./gradlew check` pasa las pruebas; necesita Java 25 y Docker.

## Licencia

[MIT](LICENSE)
