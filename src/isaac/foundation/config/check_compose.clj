(ns isaac.foundation.config.check-compose
  (:require
    [isaac.foundation.module.discovery :as discovery]
    [isaac.foundation.schema.registered-in :as registered-in]))

(def ^:private berth-key :isaac.config/check)

(defn- id-str [value]
  (cond
    (keyword? value) (str value)
    (symbol? value)  (str value)
    :else            (pr-str value)))

(defn- collision-error [check-id contributors]
  (ex-info (str "config-check collision at " check-id)
           {:check-id     check-id
            :contributors contributors
            :type         :config-check/collision}))

(defn contribution-entries [module-index]
  (->> module-index
       (mapcat (fn [[module-id entry]]
                 (for [[check-id descriptor] (sort-by key (get-in entry [:manifest berth-key] {}))]
                   {:check-id   check-id
                    :descriptor descriptor
                    :module-id  module-id})))
       (sort-by (juxt #(id-str (:module-id %)) #(id-str (:check-id %))))))

(defn- resolve-check-fn [descriptor]
  ;; SCI-hostile: never destructure {:keys [fn ...]} — `fn` is special in SCI.
  (let [sym      (or (:fn descriptor) (:fn-sym descriptor)
                     (throw (ex-info "config-check missing :fn symbol"
                                     {:type :config-check/missing-fn})))
        resolved (cond
                   (symbol? sym) sym
                   (keyword? sym) (symbol (namespace sym) (name sym))
                   (string? sym) (symbol sym)
                   :else sym)
        value    (let [v (requiring-resolve resolved)]
                   (if (var? v) @v v))]
    (if (fn? value)
      value
      (throw (ex-info (str "config-check :fn must resolve to a function: " resolved)
                      {:fn resolved :type :config-check/invalid-fn :value value})))))

(defn explicit-warnings
  "Run advisory checks against the already loaded snapshot only at CLI validation time."
  [result]
  (let [entries (contribution-entries (get-in result [:config :module-index]))]
    (vec (mapcat (fn [sym] ((resolve-check-fn {:fn sym}) result))
                 (keep #(get-in % [:descriptor :validate-warnings]) entries)))))

(defn- merge-contributions [module-index]
  (reduce
    (fn [{:keys [checks owners]} entry]
      (let [{:keys [check-id descriptor module-id]} entry
            check-fn (resolve-check-fn descriptor)]
        (if-let [existing (get owners check-id)]
          (throw (collision-error check-id [existing {:module-id module-id}]))
          {:checks (conj checks {:check-id check-id :fn check-fn})
           :owners (assoc owners check-id {:module-id module-id})})))
    {:checks [] :owners {}}
    (contribution-entries module-index)))

(defn run-checks
  ([ctx]
   (run-checks (discovery/builtin-index) ctx))
  ([module-index ctx]
   (binding [registered-in/*module-index* (merge (discovery/builtin-index)
                                                 module-index)
             registered-in/*config*       (or (:raw (:config ctx)) (:config ctx))]
     (reduce (fn [{:keys [errors warnings]} check]
               (let [check-fn (get check :fn)
                     result (check-fn ctx)
                     check-errors (:errors result)
                     check-warnings (:warnings result)]
                 {:errors   (into errors (or check-errors []))
                  :warnings (into warnings (or check-warnings []))}))
             {:errors [] :warnings []}
             (:checks (merge-contributions module-index))))))
