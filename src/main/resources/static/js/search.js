const input = document.getElementById('gbSearchInput');
const box = document.getElementById('gbSuggestions');

const getSearchSuggestions = async (query) => {
    const params = new URLSearchParams({ q: query, page: 1 });
    const res = await fetch(`/search/suggestions?${params}`);
    if (!res.ok) return [];
    return await res.json();
};

const show = () => {
    box.classList.remove('d-none');
    input.setAttribute('aria-expanded', 'true');
};
const hide = () => {
    box.classList.add('d-none');
    input.setAttribute('aria-expanded', 'false');
};

const escapeHTML = (str) =>
    String(str).replace(/[&<>"']/g, (c) => ({
        '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
    }[c]));

let timer;
let latestQuery = '';

const render = (suggestions) => {
    box.innerHTML = '';                       // clear old results
    if (!suggestions.length) {
        hide();
        return;
    }

    for (const item of suggestions) {
        // supports ["foo", "bar"] or [{ text: "foo" }, ...]
        const suggestion = typeof item === 'string' ? item : item.text;
        const searchURL = `/search/games?${new URLSearchParams({ q: suggestion })}`;

        box.insertAdjacentHTML('beforeend', `
            <a href="${escapeHTML(searchURL)}"
               class="list-group-item list-group-item-action d-flex align-items-center gap-2"
               role="option">
                <span>${escapeHTML(suggestion)}</span>
            </a>`);
    }
    show();
};

const update = () => {
    const query = input.value.trim();
    latestQuery = query;

    clearTimeout(timer);
    if (query.length < 3) {
        hide();
        box.innerHTML = '';
        return;
    }

    timer = setTimeout(async () => {          // debounce 250ms
        try {
            const suggestions = await getSearchSuggestions(query);
            if (query !== latestQuery) return; // ignore stale responses
            render(suggestions);
        } catch (err) {
            console.error('Suggestion fetch failed:', err);
            hide();
        }
    }, 250);
};

input.addEventListener('focus', update);
input.addEventListener('input', update);
document.addEventListener('click', (e) => {
    if (!input.closest('form').contains(e.target)) hide();
});
input.addEventListener('keydown', (e) => { if (e.key === 'Escape') hide(); });