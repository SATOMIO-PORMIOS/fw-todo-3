(() => {
    const section = document.querySelector(".weather-detail");
    if (!section) return;

    const statusElement = section.querySelector("[data-weather-status]");
    const periodElement = section.querySelector("[data-weather-period]");
    const noticesElement = section.querySelector("[data-weather-notices]");
    const scrollElement = section.querySelector("[data-weather-scroll]");
    const colgroup = section.querySelector("[data-weather-colgroup]");
    const tableHead = section.querySelector("[data-weather-head]");
    const tableBody = section.querySelector("[data-weather-body]");
    const metaElement = section.querySelector("[data-weather-meta]");
    const windNote = section.querySelector("[data-weather-wind-note]");
    const THREE_HOURS = 3 * 60 * 60 * 1000;
    const CLIENT_CACHE_TTL = 15 * 60 * 1000;
    const TOKYO_ZONE = "Asia/Tokyo";

    function element(tag, className, text) {
        const node = document.createElement(tag);
        if (className) node.className = className;
        if (text !== undefined && text !== null) node.textContent = String(text);
        return node;
    }

    function localDateKey(milliseconds) {
        const parts = new Intl.DateTimeFormat("en-CA", {
            timeZone: TOKYO_ZONE, year: "numeric", month: "2-digit", day: "2-digit"
        }).formatToParts(new Date(milliseconds));
        const values = Object.fromEntries(parts.map(part => [part.type, part.value]));
        return `${values.year}-${values.month}-${values.day}`;
    }

    function shiftDateKey(dateKey, days) {
        const [year, month, day] = dateKey.split("-").map(Number);
        const date = new Date(Date.UTC(year, month - 1, day + days, 12));
        return `${date.getUTCFullYear()}-${String(date.getUTCMonth() + 1).padStart(2, "0")}-${String(date.getUTCDate()).padStart(2, "0")}`;
    }

    function dateLabel(dateKey, todayKey) {
        const [year, month, day] = dateKey.split("-").map(Number);
        const weekday = new Intl.DateTimeFormat("ja-JP", {
            timeZone: TOKYO_ZONE, weekday: "short"
        }).format(new Date(Date.UTC(year, month - 1, day, 12)));
        const prefix = dateKey === todayKey ? "今日 " : dateKey === shiftDateKey(todayKey, 1) ? "明日 " : "";
        return `${prefix}${month}月${day}日（${weekday}）`;
    }

    function timeLabel(milliseconds, periodEnd) {
        if (milliseconds === periodEnd) return "24:00";
        return new Intl.DateTimeFormat("ja-JP", {
            timeZone: TOKYO_ZONE, hour: "2-digit", minute: "2-digit", hourCycle: "h23"
        }).format(new Date(milliseconds));
    }

    function dateTimeLabel(value) {
        if (!value) return "—";
        const parsed = new Date(value);
        if (Number.isNaN(parsed.getTime())) return "—";
        return new Intl.DateTimeFormat("ja-JP", {
            timeZone: TOKYO_ZONE, year: "numeric", month: "2-digit", day: "2-digit",
            weekday: "short", hour: "2-digit", minute: "2-digit", second: "2-digit", hourCycle: "h23"
        }).format(parsed);
    }

    function addNotice(message, warning = false) {
        const notice = element("p", `weather-detail-notice${warning ? " is-warning" : ""}`, message);
        noticesElement.appendChild(notice);
    }

    function readPageNavigationCache(todayKey) {
        try {
            const saved = sessionStorage.getItem(`weather-detail:${todayKey}`);
            if (!saved) return null;
            const entry = JSON.parse(saved);
            const forecastDate = entry.data && Date.parse(entry.data.periodStart);
            return Date.now() - entry.savedAt < CLIENT_CACHE_TTL
                    && Number.isFinite(forecastDate)
                    && localDateKey(forecastDate) === todayKey
                ? entry.data : null;
        } catch (error) {
            return null;
        }
    }

    function savePageNavigationCache(todayKey, data) {
        try {
            sessionStorage.setItem(`weather-detail:${todayKey}`, JSON.stringify({savedAt: Date.now(), data}));
        } catch (error) {
            // Storage may be unavailable in private browsing; the server cache still applies.
        }
    }

    function displayStatus(response) {
        const timeSeries = response.timeSeriesCache || {};
        const precipitation = response.precipitationCache || {};
        if (!response.timeSeriesAvailable) addNotice("天気・気温・風の予報は取得できませんでした。", true);
        if (!response.precipitationAvailable) addNotice("降水確率は取得できませんでした。", true);

        for (const [label, cache] of [["地域時系列予報", timeSeries], ["降水確率", precipitation]]) {
            if (cache.stale) {
                addNotice(`${label}の更新に失敗したため、前回取得した情報を表示しています（取得日時：${dateTimeLabel(cache.lastSuccessfulAt)}）。`, true);
            } else if (cache.updateFailed) {
                addNotice(`${label}の更新に失敗しました。`, true);
            }
        }

        if (!response.timeSeriesAvailable && !response.precipitationAvailable) {
            statusElement.textContent = "詳細天気予報を取得できませんでした。時間をおいて再度お試しください。";
        } else {
            statusElement.textContent = "";
        }
    }

    function buildTimeline(response) {
        const windowStart = Date.parse(response.periodStart);
        const windowEnd = Date.parse(response.periodEnd);
        const weather = Array.isArray(response.threeHourlyForecasts) ? response.threeHourlyForecasts : [];
        const rain = Array.isArray(response.precipitationForecasts) ? response.precipitationForecasts : [];
        const weatherPoints = weather.map(item => ({item, at: Date.parse(item.dateTime)}))
            .filter(point => Number.isFinite(point.at) && point.at >= windowStart && point.at <= windowEnd);
        const weatherSlots = weatherPoints.filter(point => point.at < windowEnd);
        const rainPeriods = rain.map(item => ({
            item,
            start: Date.parse(item.startDateTime),
            end: Date.parse(item.endDateTime)
        })).filter(period => Number.isFinite(period.start) && Number.isFinite(period.end)
            && period.end > period.start && period.start < windowEnd && period.end > windowStart);

        const axisStart = weatherSlots.length
            ? Math.min(...weatherSlots.map(point => point.at))
            : rainPeriods.length
                ? Math.min(...rainPeriods.map(period => Math.max(period.start, windowStart)))
                : weatherPoints.length ? Math.min(...weatherPoints.map(point => point.at)) : null;
        if (axisStart === null) return {slots: [], weatherByTime: new Map(), rainPeriods, windowEnd, todayKey: localDateKey(windowStart)};

        const latestWeather = weatherPoints.length ? Math.max(...weatherPoints.map(point => point.at)) : axisStart;
        const latestRainSlot = rainPeriods.length
            ? Math.max(...rainPeriods.map(period => Math.max(axisStart, Math.min(period.end, windowEnd) - THREE_HOURS)))
            : axisStart;
        const axisEnd = Math.min(windowEnd, Math.max(latestWeather, latestRainSlot));
        const slotTimes = new Set();
        for (let at = axisStart; at <= axisEnd; at += THREE_HOURS) slotTimes.add(at);
        for (const point of weatherPoints) slotTimes.add(point.at);
        const slots = [...slotTimes].filter(at => at >= axisStart && at <= windowEnd).sort((a, b) => a - b);
        const weatherByTime = new Map(weatherPoints.map(point => [point.at, point.item]));
        return {slots, weatherByTime, rainPeriods, windowEnd, todayKey: localDateKey(windowStart)};
    }

    function slotDateKey(milliseconds, windowEnd) {
        return localDateKey(milliseconds === windowEnd ? milliseconds - 1 : milliseconds);
    }

    function renderHeaders(timeline) {
        colgroup.replaceChildren();
        const labelColumn = element("col");
        labelColumn.style.width = "100px";
        colgroup.appendChild(labelColumn);
        timeline.slots.forEach(() => {
            const column = element("col");
            column.style.width = "var(--weather-detail-column-width)";
            colgroup.appendChild(column);
        });

        tableHead.replaceChildren();
        const daysRow = element("tr");
        const timeRow = element("tr");
        const rowHeading = element("th", "weather-detail-row-heading", "予報項目");
        rowHeading.scope = "col";
        rowHeading.rowSpan = 2;
        daysRow.appendChild(rowHeading);

        let index = 0;
        while (index < timeline.slots.length) {
            const dateKey = slotDateKey(timeline.slots[index], timeline.windowEnd);
            let count = 1;
            while (index + count < timeline.slots.length
                    && slotDateKey(timeline.slots[index + count], timeline.windowEnd) === dateKey) count++;
            const heading = element("th", "weather-detail-day-heading", dateLabel(dateKey, timeline.todayKey));
            heading.scope = "colgroup";
            heading.colSpan = count;
            heading.classList.add(dateKey === timeline.todayKey ? "weather-detail-today" : "weather-detail-tomorrow");
            if (index > 0) heading.classList.add("weather-detail-day-boundary");
            daysRow.appendChild(heading);

            for (let offset = 0; offset < count; offset++) {
                const slot = timeline.slots[index + offset];
                const timeHeading = element("th", "", timeLabel(slot, timeline.windowEnd));
                timeHeading.scope = "col";
                timeHeading.classList.add(dateKey === timeline.todayKey ? "weather-detail-today" : "weather-detail-tomorrow");
                if (offset === 0 && index > 0) timeHeading.classList.add("weather-detail-day-boundary");
                timeRow.appendChild(timeHeading);
            }
            index += count;
        }
        tableHead.append(daysRow, timeRow);
    }

    function addRowHeading(row, label) {
        const heading = element("th", "weather-detail-row-heading", label);
        heading.scope = "row";
        row.appendChild(heading);
    }

    function addBoundaryClass(cell, slot, timeline) {
        if (slotDateKey(slot, timeline.windowEnd) !== timeline.todayKey
                && timeline.slots.some(previous => previous < slot && slotDateKey(previous, timeline.windowEnd) === timeline.todayKey)) {
            cell.classList.add("weather-detail-day-boundary");
        }
    }

    function weatherIcons(name, hour) {
        if (!name) return "";
        const icons = [];
        if (name.includes("晴")) icons.push(hour >= 6 && hour < 18 ? "☀️" : "🌙");
        if (name.includes("くもり") || name.includes("曇")) icons.push("☁️");
        if (name.includes("雨")) icons.push("🌧️");
        if (name.includes("雪")) icons.push("❄️");
        if (!icons.length) icons.push("❔");
        return [...new Set(icons)].join("");
    }

    function renderWeatherCell(item, slot) {
        const cell = element("td");
        const name = item && item.weather;
        if (name) {
            const hour = Number(new Intl.DateTimeFormat("en-US", {
                timeZone: TOKYO_ZONE, hour: "2-digit", hourCycle: "h23"
            }).format(new Date(slot)));
            cell.appendChild(element("span", "weather-detail-weather-icon", weatherIcons(name, hour)));
            cell.appendChild(element("span", "weather-detail-weather-name", name));
        } else {
            cell.textContent = "—";
        }
        return cell;
    }

    function renderTemperatureCell(item) {
        const value = item && item.temperature;
        const cell = element("td", "weather-detail-temperature");
        cell.textContent = value === null || value === undefined ? "—" : `${value}℃`;
        return cell;
    }

    const windDirections = {
        "北": "↓", "北東": "↙", "東": "←", "南東": "↖",
        "南": "↑", "南西": "↗", "西": "→", "北西": "↘"
    };

    function renderWindCell(item) {
        const cell = element("td");
        const direction = item && item.windDirection;
        if (!direction) {
            cell.textContent = "—";
            return cell;
        }
        const arrow = windDirections[direction];
        if (arrow) cell.appendChild(element("span", "weather-detail-wind-arrow", arrow));
        cell.appendChild(element("span", "weather-detail-wind-name", direction));
        return cell;
    }

    function windRange(item) {
        if (!item) return null;
        if (item.windSpeedLevel === 6 || (item.windSpeedMin === 20 && item.windSpeedMax === null)) return "20以上";
        if (Number.isFinite(item.windSpeedMin) && Number.isFinite(item.windSpeedMax)) {
            return `${item.windSpeedMin}～${item.windSpeedMax}`;
        }
        return null;
    }

    function renderWindSpeedCell(item) {
        const cell = element("td");
        const range = windRange(item);
        if (range === null) {
            cell.textContent = "—";
            return cell;
        }
        const level = item.windSpeedLevel;
        const levelClass = Number.isInteger(level) && level >= 1 && level <= 6
            ? ` weather-detail-wind-level-${level}` : "";
        cell.appendChild(element("span", `weather-detail-wind-chip${levelClass}`, `${range} m/s`));
        return cell;
    }

    function renderPrecipitationRow(timeline) {
        const row = element("tr");
        addRowHeading(row, "降水確率（6時間）");
        let index = 0;
        while (index < timeline.slots.length) {
            const slot = timeline.slots[index];
            const intervalEnd = Math.min(slot + THREE_HOURS, timeline.windowEnd);
            const period = slot === timeline.windowEnd ? null : timeline.rainPeriods.find(candidate =>
                slot < candidate.end && intervalEnd > candidate.start);
            let span = 1;
            if (period) {
                while (index + span < timeline.slots.length) {
                    const nextSlot = timeline.slots[index + span];
                    const nextEnd = Math.min(nextSlot + THREE_HOURS, timeline.windowEnd);
                    if (!(nextSlot < period.end && nextEnd > period.start)) break;
                    span++;
                }
            }
            const cell = element("td", period ? "weather-detail-precipitation-cell" : "");
            cell.colSpan = span;
            addBoundaryClass(cell, slot, timeline);
            if (period) {
                const probability = period.item.probability;
                cell.appendChild(element("span", "weather-detail-precipitation-value",
                    probability === null || probability === undefined ? "—" : `${probability}%`));
                cell.appendChild(element("span", "weather-detail-subtext",
                    `${timeLabel(period.start, timeline.windowEnd)}～${timeLabel(period.end, timeline.windowEnd)}`));
            } else {
                cell.textContent = "—";
            }
            row.appendChild(cell);
            index += span;
        }
        return row;
    }

    function renderTable(response) {
        const timeline = buildTimeline(response);
        if (!timeline.slots.length) {
            if (response.timeSeriesAvailable || response.precipitationAvailable) {
                statusElement.textContent = "表示できる時間帯の予報がありません。";
            }
            return;
        }
        renderHeaders(timeline);
        tableBody.replaceChildren();

        const rows = [
            ["天気", (item, slot) => renderWeatherCell(item, slot)],
            ["気温", item => renderTemperatureCell(item)],
            ["風向", item => renderWindCell(item)],
            ["最大風速", item => renderWindSpeedCell(item)]
        ];
        for (const [label, renderer] of rows) {
            const row = element("tr");
            addRowHeading(row, label);
            timeline.slots.forEach(slot => {
                const item = timeline.weatherByTime.get(slot);
                const cell = renderer(item, slot);
                addBoundaryClass(cell, slot, timeline);
                row.appendChild(cell);
            });
            tableBody.appendChild(row);
        }
        tableBody.appendChild(renderPrecipitationRow(timeline));
        scrollElement.hidden = false;
        windNote.hidden = false;
    }

    function metadataRow(label, value) {
        metaElement.append(element("dt", "", label), element("dd", "", value || "—"));
    }

    function renderMetadata(response) {
        metaElement.replaceChildren();
        metadataRow("地域時系列予報の発表日時", dateTimeLabel(response.timeSeriesReportDateTime));
        metadataRow("降水確率の発表日時", dateTimeLabel(response.precipitationReportDateTime));
        metadataRow("地域時系列予報の取得日時", dateTimeLabel(response.timeSeriesCache?.lastSuccessfulAt));
        metadataRow("降水確率の取得日時", dateTimeLabel(response.precipitationCache?.lastSuccessfulAt));
        if (response.timeSeriesCache?.lastFailureAt) {
            metadataRow("地域時系列予報の最終取得失敗", dateTimeLabel(response.timeSeriesCache.lastFailureAt));
        }
        if (response.precipitationCache?.lastFailureAt) {
            metadataRow("降水確率の最終取得失敗", dateTimeLabel(response.precipitationCache.lastFailureAt));
        }
        metadataRow("発表官署", response.publishingOffice);
        metadataRow("情報提供元", response.informationSource);
        metaElement.hidden = false;
    }

    async function loadWeatherDetail() {
        statusElement.textContent = "詳細天気予報を読み込んでいます。";
        try {
            const todayKey = localDateKey(Date.now());
            let data = readPageNavigationCache(todayKey);
            if (!data) {
                const response = await fetch("/api/weather/detail", {headers: {Accept: "application/json"}});
                if (!response.ok) throw new Error(`HTTP ${response.status}`);
                data = await response.json();
                const updatesSucceeded = !data.timeSeriesCache?.updateFailed && !data.precipitationCache?.updateFailed;
                if ((data.timeSeriesAvailable || data.precipitationAvailable) && updatesSucceeded) {
                    savePageNavigationCache(todayKey, data);
                }
            }
            const start = new Date(data.periodStart);
            const end = new Date(data.periodEnd);
            if (Number.isNaN(start.getTime()) || Number.isNaN(end.getTime())) {
                throw new Error("表示期間を読み取れませんでした。");
            }
            periodElement.textContent = `${dateLabel(localDateKey(start.getTime()), localDateKey(start.getTime()))} から ${dateLabel(localDateKey(end.getTime() - 1), localDateKey(start.getTime()))} 24:00まで`;
            displayStatus(data);
            renderTable(data);
            renderMetadata(data);
        } catch (error) {
            scrollElement.hidden = true;
            metaElement.hidden = true;
            statusElement.textContent = "詳細天気予報を読み込めませんでした。カレンダーとTodoは引き続き利用できます。";
        }
    }

    loadWeatherDetail();
})();
