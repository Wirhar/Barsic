(function() {
    console.log("[OAuth Ext] Content script loaded on " + window.location.href);
    // Создаём порт для связи с приложением
    var port = chrome.runtime.connect({name: "tokenPort"});

    function extractTokenFromHash() {
        var hash = window.location.hash;
        if (hash && hash.indexOf('id_token') !== -1) {
            var match = hash.match(/id_token=([^&]+)/);
            if (match) {
                var token = decodeURIComponent(match[1]);
                console.log("[OAuth Ext] Token extracted from hash");
                port.postMessage({type: "token", token: token});
                // Можно также закрыть окно
                // window.close();
                return true;
            }
        }
        return false;
    }

    // Если это gsi/transform – пытаемся извлечь токен
    if (window.location.href.indexOf('gsi/transform') !== -1) {
        setTimeout(extractTokenFromHash, 500);
        // Также слушаем изменения фрагмента
        window.addEventListener('hashchange', extractTokenFromHash);
    }

    // Также перехватываем postMessage от GIS
    window.addEventListener('message', function(event) {
        if (event.data && event.data.credential) {
            console.log("[OAuth Ext] Token received via postMessage");
            port.postMessage({type: "token", token: event.data.credential});
        }
    });
})();