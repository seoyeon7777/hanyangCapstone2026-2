/* Fit. 화면 동작: 홈 무한 스크롤·토글, 찜, 설문 진행 표시.
 * 서버 REST API(/api/feed, /api/feed/scroll, /api/feed/event)를 부른다. */
(function () {
    "use strict";

    const page = document.body.dataset.page;
    const userId = document.body.dataset.user;
    const liked = new Set(JSON.parse(document.body.dataset.liked || "[]"));

    // ───────── 공통 ─────────
    async function postJson(url, body) {
        const res = await fetch(url, {
            method: "POST",
            headers: {"Content-Type": "application/json"},
            body: JSON.stringify(body),
        });
        const data = await res.json().catch(() => ({}));
        if (!res.ok) {
            const err = new Error(data.error || "요청 실패");
            err.status = res.status;
            throw err;
        }
        return data;
    }

    let toastTimer;
    function toast(message, link) {
        const el = document.getElementById("toast");
        if (!el) return;
        el.textContent = message;
        if (link) {
            const a = document.createElement("a");
            a.href = link.href;
            a.textContent = link.text;
            el.appendChild(a);
        }
        el.classList.add("show");
        clearTimeout(toastTimer);
        toastTimer = setTimeout(() => el.classList.remove("show"), link ? 6000 : 2500);
    }

    function won(n) {
        return n > 0 ? n.toLocaleString("ko-KR") + "원" : "";
    }

    /** 찜하기·찜 해제. 반응이 진단과 계속 어긋나면 재진단 안내를 띄운다 */
    async function toggleLike(productId, on) {
        try {
            const res = await postJson("/api/feed/event", {user_id: userId, product_id: productId, event: on ? "like" : "unlike"});
            if (on) liked.add(productId); else liked.delete(productId);
            if (res.need_rediagnosis) {
                toast(res.message, {href: "/survey", text: "다시 진단하기"});
            } else {
                toast(on ? "찜했어요. 비슷한 스타일을 더 보여 드릴게요." : "찜을 해제했어요.");
            }
            return true;
        } catch (e) {
            toast("찜하지 못했어요. 잠시 후 다시 시도해 주세요.");
            return false;
        }
    }

    function heartButton(productId) {
        const b = document.createElement("button");
        b.type = "button";
        b.className = "heart-btn" + (liked.has(productId) ? " liked" : "");
        b.dataset.id = productId;
        b.setAttribute("aria-pressed", liked.has(productId));
        b.setAttribute("aria-label", "찜");
        b.textContent = "♥";
        return b;
    }

    // 카드의 하트 (홈·찜 화면 공통)
    document.addEventListener("click", async (ev) => {
        const btn = ev.target.closest(".heart-btn");
        if (!btn) return;
        ev.preventDefault();
        const on = !btn.classList.contains("liked");
        if (await toggleLike(btn.dataset.id, on)) {
            btn.classList.toggle("liked", on);
            btn.setAttribute("aria-pressed", on);
            if (!on && page === "likes") {
                btn.closest(".card").remove();
                const h1 = document.querySelector(".page-head h1");
                if (h1) h1.textContent = "찜 " + document.querySelectorAll("#likeGrid .card").length;
            }
        }
    });

    function card(item, rank) {
        const el = document.createElement("article");
        el.className = "card";
        const link = document.createElement("a");
        link.className = "card-link";
        link.href = "/products/" + encodeURIComponent(item.product_id);
        const photo = document.createElement("div");
        photo.className = "card-photo";
        if (item.image_url) {
            const img = document.createElement("img");
            img.src = item.image_url;
            img.alt = item.product_name;
            img.loading = "lazy";
            photo.appendChild(img);
        }
        if (rank) {
            const r = document.createElement("span");
            r.className = "card-rank";
            r.textContent = rank;
            photo.appendChild(r);
        }
        link.appendChild(photo);
        for (const [cls, text] of [["card-brand", item.brand], ["card-name", item.product_name],
                                   ["card-price", won(item.price)], ["card-reason", item.reason]]) {
            if (!text) continue;
            const p = document.createElement("p");
            p.className = cls;
            p.textContent = text;
            link.appendChild(p);
        }
        el.appendChild(link);
        el.appendChild(heartButton(item.product_id));
        return el;
    }

    // ───────── 홈: 토글 + 추천 코디 + 무한 스크롤 ─────────
    if (page === "home") {
        const hasBody = document.body.dataset.hasBody === "true";
        const toggle = document.getElementById("modeToggle");
        const grid = document.getElementById("grid");
        const outfitsEl = document.getElementById("outfits");
        const sentinel = document.getElementById("sentinel");
        const loadMsg = document.getElementById("loadMsg");
        const retryBtn = document.getElementById("retryBtn");
        const title = document.getElementById("feedTitle");
        const bodyTitle = title.textContent;

        let mode = hasBody && toggle.checked ? "body" : "general";
        let shown = [];        // 이미 보여 준 상품 id (서버가 그 뒤를 이어 준다)
        let hasMore = true;
        let loading = false;
        let generation = 0;    // 토글을 바꾸면 늦게 온 이전 응답은 버린다

        async function loadOutfits() {
            const gen = generation;
            outfitsEl.innerHTML = '<div class="skeleton outfit-sk"></div><div class="skeleton outfit-sk"></div><div class="skeleton outfit-sk"></div>';
            try {
                const data = await postJson("/api/feed", {user_id: userId, mode});
                if (gen !== generation) return;
                const section = data.sections.find((s) => s.title === "추천 코디");
                outfitsEl.innerHTML = "";
                (section ? section.items : []).forEach((o) => outfitsEl.appendChild(outfitCard(o)));
            } catch (e) {
                if (gen === generation) outfitsEl.innerHTML = '<p class="muted">코디를 불러오지 못했어요.</p>';
            }
        }

        function outfitCard(o) {
            const box = document.createElement("div");
            box.className = "outfit";
            const pair = document.createElement("div");
            pair.className = "outfit-pair";
            for (const part of [o.top, o.bottom]) {
                const a = document.createElement("a");
                a.href = "/products/" + encodeURIComponent(part.product_id);
                const photo = document.createElement("div");
                photo.className = "card-photo";
                if (part.image_url) {
                    const img = document.createElement("img");
                    img.src = part.image_url;
                    img.alt = part.product_name;
                    img.loading = "lazy";
                    photo.appendChild(img);
                }
                const name = document.createElement("p");
                name.textContent = part.product_name;
                a.append(photo, name);
                pair.appendChild(a);
            }
            const foot = document.createElement("div");
            foot.className = "outfit-foot";
            const score = document.createElement("span");
            score.className = "outfit-score";
            score.textContent = "코디 점수 " + Math.round(o.score * 100);
            foot.appendChild(score);
            if (o.bonus) {
                const b = document.createElement("span");
                b.className = "bonus" + (o.bonus < 0 ? " minus" : "");
                b.textContent = o.bonus > 0 ? "골격 밸런스 +" + Math.round(o.bonus * 100) : "밸런스 " + Math.round(o.bonus * 100);
                foot.appendChild(b);
            }
            box.append(pair, foot);
            return box;
        }

        async function loadMore() {
            if (loading || !hasMore) return;
            loading = true;
            retryBtn.hidden = true;
            loadMsg.textContent = "불러오는 중이에요…";
            const gen = generation;
            try {
                const data = await postJson("/api/feed/scroll", {user_id: userId, mode, size: 12, shown});
                if (gen !== generation) return;
                data.items.forEach((item) => {
                    shown.push(item.product_id);
                    grid.appendChild(card(item, shown.length <= 10 ? shown.length : null));
                });
                hasMore = data.has_more;
                loadMsg.textContent = hasMore ? "" : "추천 상품을 모두 봤어요 (" + data.total + "개)";
            } catch (e) {
                if (gen !== generation) return;
                loadMsg.textContent = "불러오지 못했어요.";
                retryBtn.hidden = false;
            } finally {
                if (gen === generation) loading = false;
            }
            // 화면이 커서 바닥이 이미 보이면 이어서 더 불러온다
            if (gen === generation && hasMore && sentinel.getBoundingClientRect().top < window.innerHeight + 400) {
                loadMore();
            }
        }

        function reset() {
            generation++;
            shown = [];
            hasMore = true;
            loading = false;
            grid.innerHTML = "";
            title.textContent = mode === "body" ? bodyTitle : "취향 저격 추천";
            document.getElementById("outfitNote").textContent = mode === "body"
                ? "상의와 하의를 같이 입었을 때 골격 밸런스까지 본 조합이에요."
                : "인기와 자주 본 스타일로 고른 조합이에요. 골격 맞춤을 켜면 체형 밸런스까지 봐요.";
            loadOutfits();
            loadMore();
        }

        toggle.addEventListener("change", () => {
            mode = toggle.checked ? "body" : "general";
            toast(mode === "body" ? "골격 맞춤 추천을 켰어요." : "골격 맞춤을 껐어요. 인기·취향 순으로 보여 드려요.");
            reset();
        });
        retryBtn.addEventListener("click", loadMore);
        new IntersectionObserver((entries) => {
            if (entries.some((e) => e.isIntersecting)) loadMore();
        }, {rootMargin: "600px"}).observe(sentinel);

        reset();
    }

    // ───────── 상품 상세: 찜 버튼 ─────────
    if (page === "product") {
        const btn = document.querySelector(".like-btn");
        btn.addEventListener("click", async () => {
            const on = !btn.classList.contains("liked");
            if (await toggleLike(btn.dataset.id, on)) {
                btn.classList.toggle("liked", on);
                btn.setAttribute("aria-pressed", on);
                btn.querySelector(".like-text").textContent = on ? "찜했어요" : "찜하기";
            }
        });
    }

    // ───────── 설문: 1번부터 이어서 답한 수 ─────────
    if (page === "survey") {
        const min = Number(document.body.dataset.min || 7);
        const form = document.getElementById("surveyForm");
        const fields = Array.from(form.querySelectorAll("fieldset.question"));
        const submit = document.getElementById("submitBtn");
        const hint = document.getElementById("submitHint");
        const bar = document.getElementById("progressBar");
        const count = document.getElementById("answeredCount");

        function update() {
            let inOrder = 0;
            for (const f of fields) {
                if (f.querySelector("input:checked")) inOrder++; else break;
            }
            const total = fields.filter((f) => f.querySelector("input:checked")).length;
            count.textContent = total;
            bar.style.width = (total / fields.length * 100) + "%";
            const gap = total > inOrder;
            submit.disabled = inOrder < min || gap;
            if (gap) {
                hint.textContent = (inOrder + 1) + "번 문항이 비어 있어요. 1번부터 차례로 답해 주세요.";
            } else if (inOrder < min) {
                hint.textContent = (min - inOrder) + "문항 더 답하면 결과를 볼 수 있어요.";
            } else if (inOrder < fields.length) {
                hint.textContent = "지금 결과를 볼 수 있어요. 끝까지 답하면 더 정확해요.";
            } else {
                hint.textContent = "마지막 문항까지 답했어요!";
            }
        }

        form.addEventListener("change", (ev) => {
            update();
            // 답하면 다음 문항으로 부드럽게 이동
            const f = ev.target.closest("fieldset");
            const next = f && f.nextElementSibling;
            if (next && next.matches("fieldset.question") && !next.querySelector("input:checked")) {
                next.scrollIntoView({behavior: "smooth", block: "center"});
            }
        });
        update();
    }
})();
