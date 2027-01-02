(ns isaac.foundation.reconfigurable
  "Foundation-public protocol for config-driven components. Module
   implementors extend Reconfigurable here — not via config.berths or
   config.runtime.")

(defprotocol Reconfigurable
  (on-load           [this slice])
  (on-config-change! [this old-slice new-slice])
  (on-unload         [this slice]))

(def ^:private as-loaded
  "The protocol as it was when this namespace loaded, which is what a
   `(def Reconfigurable reconfigurable/Reconfigurable)` elsewhere holds."
  Reconfigurable)

(defn reconfigurable?
  "Whether `value` takes lifecycle calls, however it opted in. Extending a
   protocol replaces the value in its var, so one check is not enough: on the
   JVM a copy of the protocol misses what was extended later, and babashka
   matches a reified value only against the very copy it was made from
   (isaac-cgpt)."
  [value]
  (or (satisfies? Reconfigurable value)
      (satisfies? as-loaded value)))
