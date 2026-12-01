// Autocomplete for game search boxes (input[data-suggest]): likely games as you type,
// most popular first, plus a link to the full results. Arrow keys move, Enter opens.
(() => {
    const escapeHTML = (str) =>
        String(str).replace(/[&<>"']/g, (c) => ({
            '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;'
        }[c]));

    const getSuggestions = async (query) => {
        const res = await fetch(`/search/suggestions?${new URLSearchParams({ q: query })}`);
        if (!res.ok) return [];
        return await res.json();
    };

    const setup = (input) => {
        const box = document.getElementById(input.dataset.suggest);
        if (!box) return;

        const items = () => Array.from(box.querySelectorAll('a'));
        const show = () => {
            box.classList.remove('d-none');
            input.setAttribute('aria-expanded', 'true');
        };
        const hide = () => {
            box.classList.add('d-none');
            input.setAttribute('aria-expanded', 'false');
        };

        let timer;
        let latestQuery = '';
        let active = -1;

        const highlight = (index) => {
            const all = items();
            all.forEach((a) => a.classList.remove('active'));
            active = index;
            if (all[index]) {
                all[index].classList.add('active');
                all[index].scrollIntoView({ block: 'nearest' });
            }
        };

        const render = (query, games) => {
            active = -1;
            box.innerHTML = '';
            for (const g of Array.isArray(games) ? games : []) {
                const cover = g.cover
                    ? `<img src="${escapeHTML(g.cover)}" alt="" width="32" height="43" class="rounded flex-shrink-0" style="object-fit: cover;">`
                    : '<span class="rounded flex-shrink-0 bg-body-secondary" style="width: 32px; height: 43px;"></span>';
                box.insertAdjacentHTML('beforeend', `
                    <a href="/games/${encodeURIComponent(g.id)}" role="option"
                       class="list-group-item list-group-item-action d-flex align-items-center gap-2 py-1">
                        ${cover}
                        <span class="text-truncate">${escapeHTML(g.name)}</span>
                        ${g.year ? `<small class="text-muted ms-auto">${escapeHTML(g.year)}</small>` : ''}
                    </a>`);
            }
            box.insertAdjacentHTML('beforeend', `
                <a href="/search/games?${escapeHTML(new URLSearchParams({ q: query }).toString())}" role="option"
                   class="list-group-item list-group-item-action small text-muted">
                    See all results for “${escapeHTML(query)}”
                </a>`);
            show();
        };

        const update = () => {
            const query = input.value.trim();
            latestQuery = query;
            clearTimeout(timer);
            if (query.length < 2) {
                hide();
                box.innerHTML = '';
                return;
            }
            timer = setTimeout(async () => {
                try {
                    const games = await getSuggestions(query);
                    if (query !== latestQuery) return; // a newer keystroke won
                    render(query, games);
                } catch (err) {
                    hide();
                }
            }, 200);
        };

        input.addEventListener('focus', update);
        input.addEventListener('input', update);
        input.addEventListener('keydown', (e) => {
            const all = items();
            if (e.key === 'Escape') {
                hide();
            } else if (e.key === 'ArrowDown' && all.length) {
                e.preventDefault();
                show();
                highlight((active + 1) % all.length);
            } else if (e.key === 'ArrowUp' && all.length) {
                e.preventDefault();
                highlight(active <= 0 ? all.length - 1 : active - 1);
            } else if (e.key === 'Enter' && active >= 0 && all[active]) {
                e.preventDefault();
                window.location.href = all[active].href;
            }
        });
        document.addEventListener('click', (e) => {
            if (!input.closest('form').contains(e.target)) hide();
        });
    };

    document.querySelectorAll('input[data-suggest]').forEach(setup);
})();
