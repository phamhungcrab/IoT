#include "nvs_credential_store.h"

#include <Preferences.h>
#include <string.h>

namespace tb_auth {

bool NvsCredentialStore::load(char* out_device_name,
                                size_t device_name_size,
                                char* out_access_token,
                                size_t access_token_size) {
    if (out_device_name != nullptr && device_name_size > 0U) {
        out_device_name[0] = '\0';
    }
    if (out_access_token != nullptr && access_token_size > 0U) {
        out_access_token[0] = '\0';
    }

    Preferences prefs;
    if (!prefs.begin(kNamespace, true)) {
        return false;
    }

    if (out_device_name != nullptr && device_name_size > 0U) {
        prefs.getString(kKeyDeviceName, out_device_name, device_name_size);
        out_device_name[device_name_size - 1U] = '\0';
    }

    size_t token_len = 0U;
    if (out_access_token != nullptr && access_token_size > 0U) {
        token_len = prefs.getString(kKeyAccessToken, out_access_token, access_token_size);
        out_access_token[access_token_size - 1U] = '\0';
    }

    prefs.end();
    return (token_len > 0U) && (out_access_token != nullptr && out_access_token[0] != '\0');
}

bool NvsCredentialStore::save(const char* device_name, const char* access_token) {
    if (access_token == nullptr || access_token[0] == '\0') {
        return false;
    }

    Preferences prefs;
    if (!prefs.begin(kNamespace, false)) {
        return false;
    }

    bool ok = true;
    if (device_name != nullptr && device_name[0] != '\0') {
        ok = (prefs.putString(kKeyDeviceName, device_name) > 0U);
    } else {
        prefs.remove(kKeyDeviceName);
    }

    if (ok) {
        ok = (prefs.putString(kKeyAccessToken, access_token) > 0U);
    }

    prefs.end();
    return ok;
}

bool NvsCredentialStore::clear() {
    Preferences prefs;
    if (!prefs.begin(kNamespace, false)) {
        return false;
    }
    const bool ok = prefs.clear();
    prefs.end();
    return ok;
}

}  // namespace tb_auth
