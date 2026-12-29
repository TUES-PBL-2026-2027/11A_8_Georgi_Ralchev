'use strict';

const REFRESH_MS = 3000; // колкото е паузата между ходовете на ботовете

const MESSAGES = {
    WRONG_EMAIL_OR_PASSWORD: 'Грешен имейл или парола.',
    EMAIL_TAKEN: 'Вече има профил с този имейл.',
    UNKNOWN_GAME: 'Няма отворена игра с този код.',
    INVALID_INPUT: 'Провери какво си попълнил.',
    NO_CONNECTION: 'Няма връзка със сървъра.',
};

const byId = id => document.getElementById(id);
const money = new Intl.NumberFormat('bg-BG', {minimumFractionDigits: 2, maximumFractionDigits: 2});

let watched = null; // играта на екрана: {id, firstPrices, timer}

/** Изпраща заявка и връща JSON отговора. При отказ хвърля грешка с кода от сървъра. */
async function api(method, path, body) {
    let response;
    try {
        response = await fetch('/api' + path, {
            method,
            headers: body ? {'Content-Type': 'application/json'} : {},
            body: body && JSON.stringify(body),
        });
    } catch {
        throw new Error('NO_CONNECTION');
    }
    if (response.ok) {
        return response.status === 204 ? null : response.json();
    }
    const refusal = await response.json().catch(() => ({}));
    throw new Error(refusal.error ?? 'SERVER_ERROR');
}

function show(sectionId) {
    for (const section of document.querySelectorAll('main > section')) {
        section.hidden = section.id !== sectionId;
    }
    byId('logout').hidden = sectionId === 'auth';
    byId('error').hidden = true;
    window.scrollTo(0, 0);
}

function showError(error) {
    if (error.message === 'NOT_LOGGED_IN') {
        stopWatching();
        show('auth');
        return;
    }
    byId('error').textContent = MESSAGES[error.message] ?? 'Нещо се обърка. Опитай пак.';
    byId('error').hidden = false;
}

async function showGames() {
    stopWatching();
    const games = await api('GET', '/games');
    byId('game-list').replaceChildren(...games.map(game => {
        const button = document.createElement('button');
        button.className = 'quiet';
        button.textContent = game.status === 'FINISHED' ? `${game.name} (приключила)` : game.name;
        button.addEventListener('click', () => watch(game));
        const item = document.createElement('li');
        item.append(button);
        return item;
    }));
    byId('no-games').hidden = games.length > 0;
    show('games');
}

function watch(game) {
    stopWatching();
    watched = {id: game.id, firstPrices: new Map(), timer: null};
    byId('game-name').textContent = game.name;
    byId('join-code').textContent = game.joinCode;
    byId('companies').replaceChildren();
    show('market');
    refresh(watched);
}

function stopWatching() {
    clearTimeout(watched?.timer);
    watched = null;
}

/** Следващото питане се насрочва чак след отговора. Така бавна връзка не трупа заявки. */
async function refresh(game) {
    try {
        const companies = await api('GET', `/games/${game.id}/companies`);
        if (game !== watched) {
            return; // докато чакахме, потребителят е отворил друга страница
        }
        byId('companies').replaceChildren(...companies.map(company => row(company, game.firstPrices)));
        byId('error').hidden = true;
    } catch (error) {
        if (game !== watched) {
            return;
        }
        showError(error);
    }
    if (game === watched) {
        game.timer = setTimeout(() => refresh(game), REFRESH_MS);
    }
}

function row(company, firstPrices) {
    if (!firstPrices.has(company.id)) {
        firstPrices.set(company.id, company.lastPrice);
    }
    const change = (company.lastPrice / firstPrices.get(company.id) - 1) * 100;
    const direction = change > 0 ? 'up' : change < 0 ? 'down' : '';
    const sign = change > 0 ? '▲ +' : change < 0 ? '▼ ' : '';

    const name = document.createElement('td');
    const fullName = document.createElement('small');
    fullName.textContent = company.name;
    name.append(company.ticker + ' ', fullName);

    const line = document.createElement('tr');
    line.append(
        name,
        cell(company.sector),
        cell(money.format(company.lastPrice), 'number'),
        cell(`${sign}${money.format(change)}%`, `number ${direction}`),
        cell(company.priceToEarnings === null ? '–' : money.format(company.priceToEarnings), 'number'));
    return line;
}

// textContent, а не innerHTML: името на игра или играч не може да вкара код в страницата.
function cell(text, className = '') {
    const td = document.createElement('td');
    td.className = className;
    td.textContent = text;
    return td;
}

/** Праща формата и изключва бутона ѝ, докато чака, за да не се изпрати два пъти. */
function onSubmit(formId, send) {
    const form = byId(formId);
    form.addEventListener('submit', async event => {
        event.preventDefault();
        const button = form.querySelector('button');
        button.disabled = true;
        try {
            await send(Object.fromEntries(new FormData(form)));
            form.reset();
        } catch (error) {
            showError(error);
        } finally {
            button.disabled = false;
        }
    });
}

onSubmit('login', async fields => {
    await api('POST', '/auth/login', fields);
    await showGames();
});
onSubmit('register', async fields => {
    await api('POST', '/auth/register', fields);
    await showGames();
});
onSubmit('join', async fields => watch(await api('POST', '/games/join', fields)));
onSubmit('create', async fields => watch(
    await api('POST', '/games', {name: fields.name, startingCash: Number(fields.startingCash)})));
byId('back').addEventListener('click', () => showGames().catch(showError));
byId('logout').addEventListener('click', async () => {
    stopWatching();
    await api('POST', '/auth/logout').then(() => show('auth')).catch(showError);
});

showGames().catch(showError);
