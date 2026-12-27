const TEXTS = {
  en: {
    intro: 'Ask for a price. For thirty seconds it is yours, whatever the market does.', yourMoney: 'Your invented money', change: 'Change',
    from: 'From', to: 'To', askPrice: 'Ask for a price', accept: 'Accept', left: s => `Good for ${s} more seconds`, over: 'This price is over. Ask for another.',
    deal: (a, b) => `You give ${a} and get ${b}`, rate: (a, r, b) => `1 ${a} is ${r} ${b}, with our margin included`, done: (a, b) => `Done: ${a} for ${b}.`,
    TOO_LATE: 'Too late: this price is over. Ask for another.', REPLACED: 'You asked for another price, so this one no longer counts.',
    UNKNOWN: 'We do not have that price any more. Ask for another.', NOT_ENOUGH_MONEY: 'You do not have that much.', TOO_SMALL: 'That is worth less than the smallest coin.',
    SAME_CURRENCY: 'Choose two different currencies.', PRICE_TOO_OLD: 'We have no news from the market. Try again in a moment.',
    badAmount: 'That amount does not exist in that currency.', trouble: 'No answer. Try again: accepting twice only exchanges once.',
  },
  es: {
    intro: 'Pide un precio. Durante treinta segundos es tuyo, haga lo que haga el mercado.', yourMoney: 'Tu dinero inventado', change: 'Cambiar',
    from: 'De', to: 'A', askPrice: 'Pedir precio', accept: 'Aceptar', left: s => `Vale ${s} segundos más`, over: 'Este precio ha terminado. Pide otro.',
    deal: (a, b) => `Das ${a} y recibes ${b}`, rate: (a, r, b) => `1 ${a} son ${r} ${b}, con nuestro margen incluido`, done: (a, b) => `Hecho: ${a} por ${b}.`,
    TOO_LATE: 'Demasiado tarde: este precio ha terminado. Pide otro.', REPLACED: 'Has pedido otro precio, así que este ya no vale.',
    UNKNOWN: 'Ya no tenemos ese precio. Pide otro.', NOT_ENOUGH_MONEY: 'No tienes tanto.', TOO_SMALL: 'Eso vale menos que la moneda más pequeña.',
    SAME_CURRENCY: 'Elige dos monedas distintas.', PRICE_TOO_OLD: 'No tenemos noticias del mercado. Prueba en un momento.',
    badAmount: 'Esa cantidad no existe en esa moneda.', trouble: 'No hay respuesta. Prueba otra vez: aceptar dos veces solo cambia una.',
  },
};
const language = navigator.language.startsWith('es') ? 'es' : 'en';
const text = TEXTS[language];
const $ = id => document.getElementById(id);
document.documentElement.lang = language;
document.querySelectorAll('[data-text]').forEach(e => { e.textContent = text[e.dataset.text]; });
for (const [id, chosen] of [['sell', 'EUR'], ['buy', 'USD']]) {
  $(id).append(...['EUR', 'USD', 'GBP', 'JPY', 'KWD'].map(c => new Option(c, c, c === chosen, c === chosen)));
}

const money = (amount, currency) => new Intl.NumberFormat(language, { style: 'currency', currency }).format(amount);
let customer;
let offer;
let clock;

async function call(path, body) {
  const response = await fetch(path, body === undefined ? {} : { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) });
  const answer = await response.json();
  if (!response.ok) throw Object.assign(new Error(), { text: text[answer.reason] ?? (response.status === 400 ? text.badAmount : text.trouble) });
  return answer;
}

async function showWallets() {
  const wallets = await call(`customers/${customer}/wallets`);
  $('wallets').replaceChildren(...Object.entries(wallets).map(([currency, amount]) => {
    const item = document.createElement('li');
    item.textContent = money(amount, currency);
    return item;
  }));
}

function endOffer() {
  clearInterval(clock);
  $('offer').hidden = true;
}

/** The countdown uses this device's stopwatch, not its clock: a clock can be wrong by minutes. */
function countDown(start) {
  const left = offer.goodForMillis - (performance.now() - start);
  if (left <= 0) {
    endOffer();
    $('message').textContent = text.over;
    return;
  }
  $('time').value = left / offer.goodForMillis;
  $('left').textContent = text.left(Math.ceil(left / 1000));
}

$('ask').addEventListener('submit', async event => {
  event.preventDefault();
  endOffer();
  $('message').textContent = '';
  const start = performance.now();
  try {
    offer = await call('quotes', { customer, amount: $('amount').value.trim().replace(',', '.'), sell: $('sell').value, buy: $('buy').value });
    $('deal').textContent = text.deal(money(offer.gives, offer.sell), money(offer.gets, offer.buy));
    $('rate').textContent = text.rate(offer.sell, new Intl.NumberFormat(language, { maximumSignificantDigits: 6 }).format(offer.rate), offer.buy);
    $('yes').disabled = false;
    $('offer').hidden = false;
    countDown(start);
    clock = setInterval(countDown, 200, start);
    $('yes').focus();
  } catch (problem) {
    $('message').textContent = problem.text ?? text.trouble;
  }
});

$('yes').addEventListener('click', async () => {
  $('yes').disabled = true;
  try {
    const done = await call(`quotes/${offer.id}/acceptance`, {});
    endOffer();
    $('message').textContent = text.done(money(done.gave, done.sold), money(done.got, done.bought));
    await showWallets();
  } catch (problem) {
    $('message').textContent = problem.text ?? text.trouble;
    $('yes').disabled = false;
  }
});

customer = (await call('demo/customers', {})).id;
await showWallets();
