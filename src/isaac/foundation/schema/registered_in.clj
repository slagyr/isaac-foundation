(ns isaac.foundation.schema.registered-in
  "`:registered-in?` validation primitive — asserts a value is the id of a
   contribution registered to a named berth. Wired into apron's
   validations lexicon at load time so config schemas can write

     :type {:type        :keyword
            :validations [:present? [:registered-in? :isaac/component]]}

   and have the validator pull the live contribution set from the
   ambient module-index. Callers bind `*module-index*` before running
   validation (the contribution-validation pass in
   `isaac.foundation.module.lifecycle` does this); for direct use (specs,
   embedders) bind it yourself."
  (:require
    [c3kit.apron.schema :as schema]))

(def ^{:dynamic true
       :doc "Module-index the `:registered-in?` validator should resolve
            berth contributions against. nil ⇒ treated as empty."}
  *module-index* nil)

(def ^{:dynamic true
       :doc "Ambient config snapshot the `:registered-in?` validator
            reads to discover config-side contributions when the
            validation is written as `[:registered-in? <berth-id>
            <config-path>]`. nil ⇒ skip the config-side merge."}
  *config* nil)

;; Cap on listing accepted ids in the failure message, so a berth with many
;; contributions doesn't flood the error.
(def ^:private accepted-ids-list-cap 5)

(defn- berth-decl [module-index berth-id]
  (some (fn [[_ entry]]
          (get-in entry [:manifest :berths berth-id]))
        module-index))

(defn- berth-declared? [module-index berth-id]
  (boolean (berth-decl module-index berth-id)))

(defn- manifest-contribution-maps [module-index berth-id]
  (mapcat (fn [[_ entry]]
            (when-let [v (get-in entry [:manifest berth-id])]
              (when (map? v) v)))
          module-index))

(defn- manifest-contribution-ids [module-index berth-id]
  (into #{} (map key) (manifest-contribution-maps module-index berth-id)))

(defn- configurable? [[_ v]]
  (not (and (map? v) (false? (:configurable? v)))))

(defn- manifest-configurable-ids [module-index berth-id]
  (into #{}
        (comp (filter configurable?) (map key))
        (manifest-contribution-maps module-index berth-id)))

(defn- config-contribution-ids [config config-path]
  (when (and config (seq config-path))
    (let [slice (get-in config config-path)]
      (when (map? slice) (set (keys slice))))))

(defn- ->id [v]
  (cond
    (keyword? v) (name v)
    (string? v)  v
    (symbol? v)  (name v)
    :else        (str v)))

(defn- contributions-for-berth
  "Normalizes all contribution ids to plain names (strings) so the
   manifest-side (keys arrive as keywords) and config-side (keys may be
   keywords or strings depending on the user's EDN flavor) can be
   set-unioned without duplicates. `manifest-ids-fn` selects which manifest
   ids count — the full set for validation, the `:configurable?`-filtered
   set for CLI display."
  [manifest-ids-fn module-index config berth-id config-path]
  (into #{}
        (map ->id)
        (concat (or (manifest-ids-fn module-index berth-id) #{})
                (or (config-contribution-ids config config-path) #{}))))

(defn- fail!
  "Apron resolves a validation failure's message in this order:
   ex-data :message → ex-data :message → ex-message → lex default.
   Throwing with the message in ex-data lets the validator pick the
   message dynamically based on what it actually found."
  [msg]
  (throw (ex-info msg {:message msg})))

(defn- not-accepted-message
  "Starts the same however many ids there are, so one more contribution to a
   berth never changes how the failure reads (isaac-ad59)."
  [berth-id accepted]
  (let [more (- (count accepted) accepted-ids-list-cap)]
    (cond-> (str "must be one of " (vec (take accepted-ids-list-cap accepted)))
      (pos? more) (str " or " more " more registered to " berth-id))))

(defn registered-in?
  "Validation factory: pass when `value` is a contribution id registered
   to `berth-id`. Manifest contributions are always read from
   `(get-in module [:manifest berth-id])`. An optional `config-path`
   (a vector like `[:providers]`) tells the validator to ALSO union
   the keys at that path in `*config*` — used for config-berth-style
   contributions where users instantiate entries directly.

   Usage:
     `[:registered-in? :isaac/component]`               — manifest-side only
     `[:registered-in? :some.module/berth [:entries]]`  — manifest + user-config

   Distinct failure messages for unknown berth, empty contribution
   set, and bad value. Returns a validation map with a `:known` thunk that
   lists the berth's accepted ids for CLI display — a manifest contribution
   whose value is a map with `:configurable? false` is left out of `:known`
   (display only; a `:configurable? false` id is still accepted by
   `:validate`, same as any other registered contribution)."
  ([berth-id]            (registered-in? berth-id nil))
  ([berth-id config-path]
   {:validate (fn [value]
                (if (some? value)
                  (let [mi (or *module-index* {})]
                    (cond
                      (not (berth-declared? mi berth-id))
                      (fail! (str "unknown berth: " berth-id))

                      :else
                      (let [accepted (contributions-for-berth manifest-contribution-ids mi *config* berth-id config-path)]
                        (cond
                          (empty? accepted)
                          (fail! (str "no registered impls for berth " berth-id))

                          (contains? accepted (->id value))
                          true

                          :else
                          (fail! (not-accepted-message berth-id (sort accepted)))))))
                  true))
    :message  (str "must be a registered contribution to " berth-id)
    :known    (fn []
                (let [mi (or *module-index* {})]
                  (->> (contributions-for-berth manifest-configurable-ids mi *config* berth-id config-path)
                       sort
                       vec)))}))

;; Wire into apron's validation lexicon so any schema can reference the
;; factory by name: `:validations [[:registered-in? :foo/berth]]`.
(schema/update-lexicon! :validations assoc :registered-in? registered-in?)
