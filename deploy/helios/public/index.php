<?php
ini_set('default_mimetype', '');
$home = dirname(__DIR__, 2);
$lab4 = basename(__DIR__) === 'soa-lab4';
$gatewayPort = $lab4 ? 35943 : 18543;
$workerPort = $lab4 ? 35944 : 18444;
$certificate = __DIR__ . '/gateway-ca.crt';
$backend = ['url' => "https://127.0.0.1:$gatewayPort", 'cert' => $lab4 ? $certificate : "$home/soa-lab3/tls/server.crt"];
$prefix = rtrim(dirname($_SERVER['SCRIPT_NAME']), '/');
$publicBase = 'https://' . $_SERVER['HTTP_HOST'] . $prefix;

$uri = $_SERVER['REQUEST_URI'];
$query = '';
if (($q = strpos($uri, '?')) !== false) {
    $query = substr($uri, $q);
    $uri = substr($uri, 0, $q);
}
$path = str_starts_with($uri, $prefix) ? substr($uri, strlen($prefix)) : '/';
if ($path === '' || $path[0] !== '/') $path = '/' . $path;

$method = $_SERVER['REQUEST_METHOD'];

$forward = ['Origin', 'Accept', 'Content-Type', 'Accept-Language', 'If-None-Match', 'If-Modified-Since',
            'SOAPAction', 'X-HR-Trace', 'Access-Control-Request-Method', 'Access-Control-Request-Headers'];
$headers = [];
foreach ($forward as $name) {
    $key = 'HTTP_' . strtoupper(str_replace('-', '_', $name));
    if ($name === 'Content-Type' && isset($_SERVER['CONTENT_TYPE'])) $key = 'CONTENT_TYPE';
    if (isset($_SERVER[$key]) && $_SERVER[$key] !== '') $headers[] = "$name: {$_SERVER[$key]}";
}
$body = file_get_contents('php://input');
if ($body !== '') $headers[] = 'Content-Length: ' . strlen($body);

$context = stream_context_create([
    'http' => [
        'method' => $method,
        'header' => implode("\r\n", $headers),
        'content' => $body,
        'ignore_errors' => true,
        'follow_location' => 0,
        'max_redirects' => 1,
        'timeout' => 30,
        'protocol_version' => 1.1,
    ],
    'ssl' => [
        'verify_peer' => true,
        'verify_peer_name' => true,
        'peer_name' => 'localhost',
        'cafile' => $backend['cert'],
    ],
]);

$response = @file_get_contents($backend['url'] . $path . $query, false, $context);
if (!isset($http_response_header[0])) {
    http_response_code(503);
    header('Content-Type: application/json');
    echo json_encode([
        'timestamp' => gmdate('Y-m-d\TH:i:s\Z'),
        'status' => 503,
        'error' => 'Service Unavailable',
        'message' => 'Backend service is unavailable',
        'path' => $path,
    ]);
    exit;
}

$internal = ["https://127.0.0.1:$gatewayPort", "https://localhost:$gatewayPort",
             "https://localhost:$workerPort", "https://localhost:" . ($workerPort + 1)];
preg_match('#^HTTP/\S+\s+(\d{3})#', $http_response_header[0], $status);
http_response_code((int) $status[1]);
header_remove('X-Powered-By');
$skip = ['transfer-encoding', 'connection', 'content-length', 'keep-alive', 'server', 'date'];
foreach (array_slice($http_response_header, 1) as $line) {
    if (!str_contains($line, ':')) continue;
    [$name, $value] = array_map('trim', explode(':', $line, 2));
    $lower = strtolower($name);
    if (in_array($lower, $skip, true)) continue;
    if ($lower === 'location') $value = str_replace($internal, $publicBase, $value);
    header("$name: $value", false);
}
// Metro builds metadata URLs from the internal request, which has no user-directory prefix.
if ($lab4 && $method === 'GET' && $path === '/soap/hr' && (int) $status[1] === 200
    && preg_match('/^\?(?:wsdl|xsd)(?:=|&|$)/i', $query) && is_string($response)) {
    $address = htmlspecialchars($publicBase . '/soap/hr', ENT_QUOTES | ENT_XML1, 'UTF-8');
    $response = preg_replace_callback(
        '~(\s(?:schemaLocation|location)\s*=\s*)(["\'])(?:https?://[^/"\'\s]+)?/soap/hr(?=[?"\'])~',
        static fn($m) => $m[1] . $m[2] . $address,
        $response
    );
}
if ($method !== 'HEAD') echo $response;
