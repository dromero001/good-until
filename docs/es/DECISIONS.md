# Good Until — decisiones

[In English](../DECISIONS.md)

## 1. Un sí cuenta desde que llega, y puede tardar dos segundos más

Al cliente le decimos treinta segundos y aceptamos el sí durante treinta y dos. Esos dos segundos de más son para el viaje: quien pulsó en el segundo 29 cumplió
su parte. No se anuncian, porque entonces la gente contaría con ellos.

Lo que se cronometra es **cuándo nos llega el sí por primera vez**, no cuándo lo atendemos. Ese momento se apunta en Redis, junto a la promesa, antes de tocar la base de
datos. Si la base de datos está ocupada y el cliente tiene que decir que sí otra vez, cuenta el primero. Y un sí repetido mientras se atiende el primero lo espera y recibe el mismo
cambio, en vez de un «demasiado tarde».

Si tampoco contesta Redis, el sí no ha quedado apuntado y los treinta segundos siguen corriendo. Y el sí de quien no tiene el dinero no le guarda el precio: si lo hiciera, sería una forma de
tener cinco minutos en vez de treinta segundos.

La página hace la cuenta atrás con el cronómetro del dispositivo y no con su reloj, que puede estar minutos mal.

## 2. Una promesa cada vez

Un precio garantizado es una apuesta gratis contra el banco: si el mercado se mueve a tu favor, aceptas, y si no, lo dejas pasar. Con una promesa eso vale
poco, y lo paga el margen. Quien pudiera juntar sesenta se quedaría con la mejor.

Por eso **pedir un precio nuevo renuncia al anterior**, para las mismas dos monedas en cualquier sentido. Salvo que el cliente ya le hubiera dicho que sí.

## 3. Lo que no llega a un céntimo se queda en el banco

Las cantidades se redondean hacia abajo, siempre. El cliente pierde menos de un céntimo, un yen o una milésima de dinar, y a cambio ninguna combinación de cambios
hace aparecer dinero. Redondear al más cercano parece más justo hasta que alguien cambia un yen diez mil veces.

El precio que ve el cliente también se redondea hacia abajo antes de usarlo, y la página enseña todas sus cifras: la cuenta se puede repetir a mano.

## 4. Las promesas en Redis, el dinero en PostgreSQL

Una promesa vive unos segundos y perderla no le cuesta dinero a nadie: el cliente pide otra. Un cambio es para siempre.

El cambio tiene como clave primaria el identificador de la promesa, así que **una promesa solo se puede usar una vez** aunque Redis olvide que se usó. Aceptar otra vez
devuelve el cambio ya hecho.

## 5. Los monederos se bloquean siempre en el mismo orden

Un cambio toca dos monederos. Si uno bloqueara los euros y esperara los yenes mientras otro bloquea los yenes y espera los euros, esperarían para siempre. Se bloquean
siempre en el orden de la lista de monedas, vaya el cambio hacia donde vaya.

La posición del propio banco no está en una fila, porque todos los cambios de todos los clientes harían cola por ella. Es la suma de sus apuntes.

## 6. Más margen los fines de semana

El mercado cierra de viernes a domingo, a las 17:00 de Nueva York. El precio que tenemos es el del viernes y el del lunes puede ser otro. El margen pasa del 0,3 % al
1 %, y la página dice cuál es. Sigue el reloj de Nueva York, que no cambia al horario de verano el mismo día que el de Europa.

Con el mercado abierto no se ofrece un precio de hace más de cinco segundos. Con el mercado cerrado, se ofrece el último.

## Límites conocidos

- **Nadie se identifica**: quien sepa el identificador de un cliente puede cambiar su dinero.
- El mercado es inventado y cualquiera puede calcular su próximo precio. Para que nadie gane por saberlo, una moneda se mueve menos que el margen de un cambio. Un mercado de verdad no garantiza eso.
- El banco no compra en ningún sitio lo que vende, así que asume todo el riesgo de que el precio se mueva.
- Varias copias del servicio necesitan relojes que coincidan: dos segundos de diferencia se comerían el tiempo del viaje.
- Nada limita cuántos precios pide un cliente, solo cuántos puede conservar.
