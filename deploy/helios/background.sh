# The lab-4 process writes directly to its log to save a supervisor thread per service.
pid_matches() {
  local file=$1 marker=$2 pid
  [[ -s "$file" ]] && read -r pid < "$file" && [[ "$pid" =~ ^[0-9]+$ ]] &&
    [[ "$(ps -ww -p "$pid" -o command= 2>/dev/null)" == *"$marker"* ]]
}

background() {
  local name=$1
  shift
  if [[ "$SOA_LAB" == soa-lab4 ]]; then
    nohup "$@" </dev/null >>"$SOA_HOME/logs/$name.log" 2>&1 &
    printf '%s\n' "$!" > "$SOA_HOME/run/$name.pid"
  else
    daemon -p "$SOA_HOME/run/$name.pid" -o "$SOA_HOME/logs/$name.log" -f "$@"
  fi
}
