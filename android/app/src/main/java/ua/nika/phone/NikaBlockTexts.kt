package ua.nika.phone

import android.content.Context

/**
 * Version 6: the texts of the caller ID, the blocking, the forwarding and the barring, in 5 languages.
 * One line per key: key|Українська|English|Русский|Беларуская|Polski. {0}, {1} are filled in.
 */
object BT {
  private val P1 =
    """
cv_title|Що показувати в контактах|What to show in contacts|Что показывать в контактах|Што паказваць у кантактах|Co pokazywać w kontaktach
cv_0|Тільки ім'я|Name only|Только имя|Толькі імя|Tylko nazwa
cv_1|Ім'я і номер|Name and number|Имя и номер|Імя і нумар|Nazwa i numer
cv_2|Ім'я, номер і звідки контакт|Name, number and where the contact is from|Имя, номер и откуда контакт|Імя, нумар і адкуль кантакт|Nazwa, numer i skąd kontakt
cv_now|Що показувати в контактах: {0}|What to show in contacts: {0}|Что показывать в контактах: {0}|Што паказваць у кантактах: {0}|Co pokazywać w kontaktach: {0}
bk_title|Визначник і блокування|Caller ID and blocking|Определитель и блокировка|Вызначальнік і блакаванне|Identyfikacja i blokowanie
bk_need_default|Блокування працює, коли «Телефон» — додаток для дзвінків за замовчуванням. Зараз він не за замовчуванням.|Blocking works when Phone is the default phone app. It is not the default now.|Блокировка работает, когда «Телефон» — приложение для звонков по умолчанию. Сейчас он не по умолчанию.|Блакаванне працуе, калі «Тэлефон» — праграма для званкоў па змаўчанні. Зараз ён не па змаўчанні.|Blokowanie działa, gdy Telefon jest domyślną aplikacją do połączeń. Teraz nie jest domyślny.
bk_status_def|«Телефон» за замовчуванням: блокування працює.|Phone is the default: blocking works.|«Телефон» по умолчанию: блокировка работает.|«Тэлефон» па змаўчанні: блакаванне працуе.|Telefon jest domyślny: blokowanie działa.
bk_make_default|Зробити «Телефон» за замовчуванням|Make Phone the default|Сделать «Телефон» по умолчанию|Зрабіць «Тэлефон» па змаўчанні|Ustaw Telefon jako domyślny
bk_on|Блокування увімкнено (головний вимикач)|Blocking is on (main switch)|Блокировка включена (главный выключатель)|Блакаванне ўключана (галоўны выключальнік)|Blokowanie włączone (główny przełącznik)
bk_sim_block|{0}: блокування вхідних|{0}: blocking incoming calls|{0}: блокировка входящих|{0}: блакаванне ўваходных|{0}: blokowanie przychodzących
bk_common|Загальні налаштування блокування|Common blocking settings|Общие настройки блокировки|Агульныя налады блакавання|Wspólne ustawienia blokowania
bk_black|Чорний список ({0})|Black list ({0})|Чёрный список ({0})|Чорны спіс ({0})|Czarna lista ({0})
bk_white|Білий список ({0})|White list ({0})|Белый список ({0})|Белы спіс ({0})|Biała lista ({0})
bk_cid|Визначник номера і мої позначки|Caller ID and my labels|Определитель номера и мои метки|Вызначальнік нумара і мае пазнакі|Identyfikacja numeru i moje etykiety
bk_log|Журнал заблокованих ({0})|Blocked calls log ({0})|Журнал заблокированных ({0})|Журнал заблакаваных ({0})|Dziennik zablokowanych ({0})
bk_fwd|{0}: переадресація|{0}: call forwarding|{0}: переадресация|{0}: пераадрасацыя|{0}: przekierowanie
bk_bar|{0}: заборона дзвінків (оператор)|{0}: call barring (operator)|{0}: запрет звонков (оператор)|{0}: забарона званкоў (аператар)|{0}: blokada połączeń (operator)
bk_out|Заборона вихідних у «Телефоні»|Outgoing restriction in Phone|Запрет исходящих в «Телефоне»|Забарона выходных у «Тэлефоне»|Ograniczenie wychodzących w Telefonie
bk_hidden|Приховані номери|Hidden numbers|Скрытые номера|Схаваныя нумары|Numery zastrzeżone
bk_h0|Пропускати|Allow|Пропускать|Прапускаць|Przepuszczaj
bk_h1|Блокувати|Block|Блокировать|Блакаваць|Blokuj
bk_unknown|Невідомі номери (немає в контактах)|Unknown numbers (not in contacts)|Неизвестные номера (нет в контактах)|Невядомыя нумары (няма ў кантактах)|Nieznane numery (brak w kontaktach)
bk_u0|Пропускати|Allow|Пропускать|Прапускаць|Przepuszczaj
bk_u1|Блокувати одразу|Block at once|Блокировать сразу|Блакаваць адразу|Blokuj od razu
bk_u2|Блокувати після першого скидання|Block after the first reject|Блокировать после первого сброса|Блакаваць пасля першага скідання|Blokuj po pierwszym odrzuceniu
bk_u3|Перший пропустити, повторні блокувати|Let the first call ring, block repeats|Первый пропустить, повторные блокировать|Першы прапусціць, паўторныя блакаваць|Pierwsze przepuść, kolejne blokuj
bk_u4|Тільки казати, хто дзвонить|Only say who is calling|Только говорить, кто звонит|Толькі казаць, хто звоніць|Tylko mów, kto dzwoni
bk_all|Блокувати всі вхідні, крім білого списку|Block all incoming calls except the white list|Блокировать все входящие, кроме белого списка|Блакаваць усе ўваходныя, акрамя белага спіса|Blokuj wszystkie przychodzące poza białą listą
bk_all_warn|Усі вхідні дзвінки на {0}, крім білого списку, буде заблоковано, навіть від контактів. Увімкнути?|All incoming calls on {0}, except the white list, will be blocked, even from contacts. Turn on?|Все входящие звонки на {0}, кроме белого списка, будут заблокированы, даже от контактов. Включить?|Усе ўваходныя званкі на {0}, акрамя белага спіса, будуць заблакаваныя, нават ад кантактаў. Уключыць?|Wszystkie przychodzące na {0}, poza białą listą, będą blokowane, nawet od kontaktów. Włączyć?
bk_ask|Після скидання питати «Заблокувати цей номер?» (якщо вимкнено — блокувати одразу)|After a reject ask «Block this number?» (if off, block at once)|После сброса спрашивать «Заблокировать этот номер?» (если выключено — блокировать сразу)|Пасля скідання пытаць «Заблакаваць гэты нумар?» (калі выключана — блакаваць адразу)|Po odrzuceniu pytaj «Zablokować ten numer?» (gdy wyłączone, blokuj od razu)
bk_window|«Повторний дзвінок» — це дзвінок протягом|A «repeat call» is a call within|«Повторный звонок» — это звонок в течение|«Паўторны званок» — гэта званок на працягу|«Kolejne połączenie» to połączenie w ciągu
bk_w1|1 години|1 hour|1 часа|1 гадзіны|1 godziny
bk_w24|1 доби|1 day|1 суток|1 сутак|1 doby
bk_w0|будь-коли пізніше|any time later|в любое время позже|у любы час пазней|kiedykolwiek później
bk_urgent|Пропускати, якщо той самий номер дзвонить удруге за 3 хвилини (може бути щось термінове)|Let it ring if the same number calls again within 3 minutes (it may be urgent)|Пропускать, если тот же номер звонит повторно за 3 минуты (может быть что-то срочное)|Прапускаць, калі той самы нумар звоніць зноў за 3 хвіліны (можа быць нешта тэрміновае)|Przepuszczaj, gdy ten sam numer dzwoni ponownie w ciągu 3 minut (może być pilne)
bk_silent|Заблокований дзвінок не скидати, а дзвонити без звуку|Do not reject a blocked call, let it ring silently|Заблокированный звонок не сбрасывать, а звонить без звука|Заблакаваны званок не скідаць, а званіць без гуку|Nie odrzucaj zablokowanego połączenia, niech dzwoni bez dźwięku
bk_calllog|Записувати заблоковані дзвінки в журнал дзвінків телефона|Write blocked calls to the phone's call log|Записывать заблокированные звонки в журнал звонков телефона|Запісваць заблакаваныя званкі ў журнал званкоў тэлефона|Zapisuj zablokowane połączenia w rejestrze telefonu
bk_notify|Показувати сповіщення про заблокований дзвінок|Show a notification about a blocked call|Показывать уведомление о заблокированном звонке|Паказваць апавяшчэнне пра заблакаваны званок|Pokazuj powiadomienie o zablokowanym połączeniu
bk_night|Нічний режим: блокувати всіх, крім контактів і білого списку|Night mode: block everyone except contacts and the white list|Ночной режим: блокировать всех, кроме контактов и белого списка|Начны рэжым: блакаваць усіх, акрамя кантактаў і белага спіса|Tryb nocny: blokuj wszystkich poza kontaktami i białą listą
bk_from|З (наприклад 22:00)|From (e.g. 22:00)|С (например 22:00)|З (напрыклад 22:00)|Od (np. 22:00)
bk_to|До (наприклад 07:00)|Until (e.g. 07:00)|До (например 07:00)|Да (напрыклад 07:00)|Do (np. 07:00)
"""

  private val P2 =
    """
bk_add_num|Додати номер|Add a number|Добавить номер|Дадаць нумар|Dodaj numer
bk_add_prefix|Додати початок номера (наприклад +7 або 0800)|Add the start of a number (e.g. +7 or 0800)|Добавить начало номера (например +7 или 0800)|Дадаць пачатак нумара (напрыклад +7 або 0800)|Dodaj początek numeru (np. +7 lub 0800)
bk_from_log|Додати з нещодавніх дзвінків|Add from recent calls|Добавить из недавних звонков|Дадаць з нядаўніх званкоў|Dodaj z ostatnich połączeń
bk_from_contacts|Додати з контактів|Add from contacts|Добавить из контактов|Дадаць з кантактаў|Dodaj z kontaktów
bk_tap_remove|Подвійний дотик на номері прибирає його зі списку.|Double tap a number to remove it from the list.|Двойное касание номера убирает его из списка.|Падвойны дотык на нумары прыбірае яго са спіса.|Dwukrotne dotknięcie numeru usuwa go z listy.
bk_remove_q|Прибрати {0} зі списку?|Remove {0} from the list?|Убрать {0} из списка?|Прыбраць {0} са спіса?|Usunąć {0} z listy?
bk_remove|Прибрати|Remove|Убрать|Прыбраць|Usuń
bk_empty|Список порожній|The list is empty|Список пуст|Спіс пусты|Lista jest pusta
bk_prefix_item|усі номери, що починаються з {0}|all numbers starting with {0}|все номера, начинающиеся с {0}|усе нумары, што пачынаюцца з {0}|wszystkie numery zaczynające się od {0}
bk_sms|Блокувати також SMS від номерів чорного списку (системний список, для обох SIM разом)|Also block SMS from black-list numbers (system list, both SIMs together)|Блокировать также SMS от номеров чёрного списка (системный список, для обеих SIM вместе)|Блакаваць таксама SMS ад нумароў чорнага спіса (сістэмны спіс, для абедзвюх SIM разам)|Blokuj też SMS od numerów z czarnej listy (lista systemowa, obie SIM razem)
bk_sms_note|SMS блокуються через системний список заблокованих номерів Android. Він спільний для обох SIM і не працює для початків номерів. Деякі SMS-додатки можуть його не враховувати.|SMS are blocked through the Android system blocked list. It is shared by both SIMs and does not work for number starts. Some SMS apps may ignore it.|SMS блокируются через системный список заблокированных номеров Android. Он общий для обеих SIM и не работает для начал номеров. Некоторые SMS-приложения могут его не учитывать.|SMS блакуюцца праз сістэмны спіс заблакаваных нумароў Android. Ён агульны для абедзвюх SIM і не працуе для пачаткаў нумароў. Некаторыя SMS-праграмы могуць яго не ўлічваць.|SMS są blokowane przez systemową listę zablokowanych numerów Androida. Jest wspólna dla obu SIM i nie działa dla początków numerów. Niektóre aplikacje SMS mogą ją pomijać.
bk_sys_open|Відкрити системний список заблокованих|Open the system blocked list|Открыть системный список заблокированных|Адкрыць сістэмны спіс заблакаваных|Otwórz systemową listę zablokowanych
bk_sys_fail|Телефон не дозволив записати номер у системний список. «Телефон» має бути за замовчуванням.|The phone did not allow writing to the system list. Phone must be the default.|Телефон не разрешил записать номер в системный список. «Телефон» должен быть по умолчанию.|Тэлефон не дазволіў запісаць нумар у сістэмны спіс. «Тэлефон» мусіць быць па змаўчанні.|Telefon nie pozwolił zapisać numeru na liście systemowej. Telefon musi być domyślny.
bk_number|Номер|Number|Номер|Нумар|Numer
bk_save|Зберегти|Save|Сохранить|Захаваць|Zapisz
bk_cancel|Скасувати|Cancel|Отмена|Скасаваць|Anuluj
bk_ok|Гаразд|OK|ОК|Добра|OK
bk_added|Додано: {0}|Added: {0}|Добавлено: {0}|Дададзена: {0}|Dodano: {0}
bk_blocked_now|Номер {0} заблоковано|Number {0} is blocked|Номер {0} заблокирован|Нумар {0} заблакаваны|Numer {0} zablokowany
bk_ask_title|Заблокувати номер {0}?|Block number {0}?|Заблокировать номер {0}?|Заблакаваць нумар {0}?|Zablokować numer {0}?
bk_ask_text|Ви скинули дзвінок з невідомого номера.|You rejected a call from an unknown number.|Вы сбросили звонок с неизвестного номера.|Вы скінулі званок з невядомага нумара.|Odrzucono połączenie z nieznanego numeru.
bk_ask_yes|Заблокувати|Block|Заблокировать|Заблакаваць|Zablokuj
bk_ch_block|Заблоковані дзвінки|Blocked calls|Заблокированные звонки|Заблакаваныя званкі|Zablokowane połączenia
bk_notif_blocked|Заблоковано дзвінок: {0}|Call blocked: {0}|Заблокирован звонок: {0}|Заблакаваны званок: {0}|Zablokowano połączenie: {0}
bk_r_black|чорний список|black list|чёрный список|чорны спіс|czarna lista
bk_r_hidden|прихований номер|hidden number|скрытый номер|схаваны нумар|numer zastrzeżony
bk_r_unknown|невідомий номер|unknown number|неизвестный номер|невядомы нумар|nieznany numer
bk_r_repeat|повторний дзвінок невідомого номера|repeat call of an unknown number|повторный звонок неизвестного номера|паўторны званок невядомага нумара|kolejne połączenie z nieznanego numeru
bk_r_all|блокування всіх вхідних|all incoming blocked|блокировка всех входящих|блакаванне ўсіх уваходных|blokada wszystkich przychodzących
bk_r_night|нічний режим|night mode|ночной режим|начны рэжым|tryb nocny
bk_log_clear|Очистити журнал|Clear the log|Очистить журнал|Ачысціць журнал|Wyczyść dziennik
bk_hidden_name|Прихований номер|Hidden number|Скрытый номер|Схаваны нумар|Numer zastrzeżony
bk_cid_on|Для невідомих номерів казати оператора або країну|For unknown numbers say the operator or country|Для неизвестных номеров говорить оператора или страну|Для невядомых нумароў казаць аператара або краіну|Dla nieznanych numerów mów operatora lub kraj
bk_cid_note|Оператор визначається за кодом номера, без інтернету. Якщо людина перенесла номер до іншого оператора, назва може бути неточною.|The operator is found by the number code, without the internet. If the number was moved to another operator, the name may be wrong.|Оператор определяется по коду номера, без интернета. Если человек перенёс номер к другому оператору, название может быть неточным.|Аператар вызначаецца па кодзе нумара, без інтэрнэту. Калі чалавек перанёс нумар да іншага аператара, назва можа быць недакладнай.|Operator jest ustalany po kodzie numeru, bez internetu. Jeśli numer przeniesiono do innego operatora, nazwa może być błędna.
bk_tags|Мої позначки ({0})|My labels ({0})|Мои метки ({0})|Мае пазнакі ({0})|Moje etykiety ({0})
bk_add_tag|Додати позначку (наприклад «спам», «доставка»)|Add a label (e.g. «spam», «delivery»)|Добавить метку (например «спам», «доставка»)|Дадаць пазнаку (напрыклад «спам», «дастаўка»)|Dodaj etykietę (np. «spam», «dostawa»)
bk_tag|Позначка|Label|Метка|Пазнака|Etykieta
bk_kyivstar|Київстар|Kyivstar|Киевстар|Кіеўстар|Kyivstar
bk_vodafone|Vodafone|Vodafone|Vodafone|Vodafone|Vodafone
bk_lifecell|lifecell|lifecell|lifecell|lifecell|lifecell
bk_ua_mobile|мобільний, Україна|Ukrainian mobile|мобильный, Украина|мабільны, Украіна|komórkowy, Ukraina
bk_landline|міський, Україна|Ukrainian landline|городской, Украина|гарадскі, Украіна|stacjonarny, Ukraina
bk_kyiv|міський, Київ|landline, Kyiv|городской, Киев|гарадскі, Кіеў|stacjonarny, Kijów
bk_freeline|безкоштовна лінія|toll-free line|бесплатная линия|бясплатная лінія|infolinia bezpłatna
bk_foreign|іноземний номер, {0}|foreign number, {0}|иностранный номер, {0}|замежны нумар, {0}|numer zagraniczny, {0}
"""

  private val P3 =
    """
bk_fwd_note|Переадресація вмикається кодами оператора для цієї SIM. Результат покаже сам телефон. Переадресовані дзвінки оператор може тарифікувати.|Forwarding is set with operator codes for this SIM. The phone shows the result. The operator may charge for forwarded calls.|Переадресация включается кодами оператора для этой SIM. Результат покажет сам телефон. Переадресованные звонки оператор может тарифицировать.|Пераадрасацыя ўключаецца кодамі аператара для гэтай SIM. Вынік пакажа сам тэлефон. Пераадрасаваныя званкі аператар можа тарыфікаваць.|Przekierowanie ustawia się kodami operatora dla tej SIM. Wynik pokaże telefon. Operator może naliczać opłaty za przekierowane połączenia.
bk_f21|Завжди|Always|Всегда|Заўсёды|Zawsze
bk_f67|Якщо зайнято|When busy|Если занято|Калі занята|Gdy zajęte
bk_f61|Якщо не відповідаю|When I don't answer|Если не отвечаю|Калі не адказваю|Gdy nie odbieram
bk_f62|Якщо недоступний|When unreachable|Если недоступен|Калі недаступны|Gdy niedostępny
bk_f004|Усі умовні (зайнято, не відповідаю, недоступний)|All conditional (busy, no answer, unreachable)|Все условные (занято, не отвечаю, недоступен)|Усе ўмоўныя (занята, не адказваю, недаступны)|Wszystkie warunkowe (zajęte, brak odpowiedzi, niedostępny)
bk_f_cancel_all|Скасувати всю переадресацію|Cancel all forwarding|Отменить всю переадресацию|Скасаваць усю пераадрасацыю|Anuluj wszystkie przekierowania
bk_turn_on|Увімкнути|Turn on|Включить|Уключыць|Włącz
bk_turn_off|Вимкнути|Turn off|Выключить|Выключыць|Wyłącz
bk_check|Перевірити стан|Check the status|Проверить состояние|Праверыць стан|Sprawdź stan
bk_fwd_to|На який номер переадресувати|Forward to which number|На какой номер переадресовать|На які нумар пераадрасаваць|Na jaki numer przekierować
bk_secs|Через скільки секунд|After how many seconds|Через сколько секунд|Праз колькі секунд|Po ilu sekundach
bk_sec_n|{0} секунд|{0} seconds|{0} секунд|{0} секунд|{0} sekund
bk_sending|Надсилаю код {0} через {1}|Sending code {0} via {1}|Отправляю код {0} через {1}|Адпраўляю код {0} праз {1}|Wysyłam kod {0} przez {1}
bk_bar_note|Заборону вмикає оператор. Потрібен пароль заборони (часто 0000). Не всі оператори це підтримують: якщо ні, телефон покаже помилку.|Barring is done by the operator. A barring password is needed (often 0000). Not all operators support it: if not, the phone shows an error.|Запрет включает оператор. Нужен пароль запрета (часто 0000). Не все операторы это поддерживают: если нет, телефон покажет ошибку.|Забарону ўключае аператар. Патрэбны пароль забароны (часта 0000). Не ўсе аператары гэта падтрымліваюць: калі не, тэлефон пакажа памылку.|Blokadę włącza operator. Potrzebne jest hasło blokady (często 0000). Nie każdy operator to obsługuje: jeśli nie, telefon pokaże błąd.
bk_pw|Пароль заборони|Barring password|Пароль запрета|Пароль забароны|Hasło blokady
bk_b33|Усі вихідні|All outgoing|Все исходящие|Усе выходныя|Wszystkie wychodzące
bk_b331|Вихідні міжнародні|International outgoing|Исходящие международные|Выходныя міжнародныя|Wychodzące międzynarodowe
bk_b35|Усі вхідні|All incoming|Все входящие|Усе ўваходныя|Wszystkie przychodzące
bk_b351|Вхідні в роумінгу|Incoming while roaming|Входящие в роуминге|Уваходныя ў роўмінгу|Przychodzące w roamingu
bk_b330|Скасувати всі заборони|Cancel all barring|Отменить все запреты|Скасаваць усе забароны|Anuluj wszystkie blokady
bk_b_pw_change|Змінити пароль заборони|Change the barring password|Изменить пароль запрета|Змяніць пароль забароны|Zmień hasło blokady
bk_old_pw|Старий пароль|Old password|Старый пароль|Стары пароль|Stare hasło
bk_new_pw|Новий пароль (4 цифри)|New password (4 digits)|Новый пароль (4 цифры)|Новы пароль (4 лічбы)|Nowe hasło (4 cyfry)
bk_out_on|Дзвонити тільки на контакти і білий список|Call only contacts and the white list|Звонить только на контакты и белый список|Званіць толькі на кантакты і белы спіс|Dzwoń tylko do kontaktów i białej listy
bk_out_note|Діє для дзвінків із цього додатка. Екстрені номери (101, 102, 103, 104, 112) і коди з * та # працюють завжди.|Works for calls from this app. Emergency numbers (101, 102, 103, 104, 112) and codes with * and # always work.|Действует для звонков из этого приложения. Экстренные номера (101, 102, 103, 104, 112) и коды с * и # работают всегда.|Дзейнічае для званкоў з гэтай праграмы. Экстраныя нумары (101, 102, 103, 104, 112) і коды з * і # працуюць заўсёды.|Działa dla połączeń z tej aplikacji. Numery alarmowe (101, 102, 103, 104, 112) i kody z * i # działają zawsze.
bk_pin_set|PIN-код для вимкнення (необов'язково)|PIN to turn it off (optional)|PIN-код для выключения (необязательно)|PIN-код для выключэння (неабавязкова)|PIN do wyłączenia (opcjonalnie)
bk_pin_ask|Введіть PIN-код|Enter the PIN|Введите PIN-код|Увядзіце PIN-код|Wpisz PIN
bk_pin_wrong|Неправильний PIN-код|Wrong PIN|Неправильный PIN-код|Няправільны PIN-код|Błędny PIN
bk_out_denied|Дзвінки на цей номер заборонено в налаштуваннях «Телефону»|Calls to this number are not allowed in the Phone settings|Звонки на этот номер запрещены в настройках «Телефона»|Званкі на гэты нумар забаронены ў наладах «Тэлефона»|Połączenia z tym numerem są zablokowane w ustawieniach Telefonu
bk_role|Дозволити блокування, коли «Телефон» не за замовчуванням (Android 10 і новіші)|Allow blocking when Phone is not the default (Android 10 and newer)|Разрешить блокировку, когда «Телефон» не по умолчанию (Android 10 и новее)|Дазволіць блакаванне, калі «Тэлефон» не па змаўчанні (Android 10 і навейшыя)|Zezwól na blokowanie, gdy Telefon nie jest domyślny (Android 10 i nowsze)
bk_status_role|Блокування дозволено як «фільтр дзвінків».|Blocking is allowed as call screening.|Блокировка разрешена как «фильтр звонков».|Блакаванне дазволена як «фільтр званкоў».|Blokowanie dozwolone jako filtr połączeń.
bk_choose|Вибрати|Choose|Выбрать|Выбраць|Wybierz
bk_m_block|Заблокувати номер|Block the number|Заблокировать номер|Заблакаваць нумар|Zablokuj numer
bk_m_unblock|Розблокувати номер|Unblock the number|Разблокировать номер|Разблакаваць нумар|Odblokuj numer
bk_m_white|Додати в білий список|Add to the white list|Добавить в белый список|Дадаць у белы спіс|Dodaj do białej listy
bk_m_tag|Позначка для номера|Label for the number|Метка для номера|Пазнака для нумара|Etykieta numeru
bk_unblocked|Номер {0} розблоковано|Number {0} is unblocked|Номер {0} разблокирован|Нумар {0} разблакаваны|Numer {0} odblokowany
"""

  private val map: HashMap<String, List<String>> by lazy {
    val m = HashMap<String, List<String>>()
    for (part in listOf(P1, P2, P3)) {
      for (line in part.split("\n")) {
        val f = line.split("|")
        if (f.size >= 6) m[f[0].trim()] = f.subList(1, 6)
      }
    }
    m
  }

  /** 0 uk, 1 en, 2 ru, 3 be, 4 pl; other languages get English. */
  fun lang(c: Context): Int {
    val l =
      try {
        c.resources.configuration.locales[0].language
      } catch (e: Throwable) {
        "en"
      }
    return when (l) {
      "uk" -> 0
      "ru" -> 2
      "be" -> 3
      "pl" -> 4
      else -> 1
    }
  }

  @JvmStatic
  fun t(c: Context, key: String, vararg args: Any): String {
    val row = map[key] ?: return key
    var s = row[lang(c)]
    for (i in args.indices) s = s.replace("{" + i + "}", args[i].toString())
    return s
  }
}
