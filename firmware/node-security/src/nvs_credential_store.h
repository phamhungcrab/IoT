#pragma once

#include "tb_provisioning.h"

namespace tb_auth {

class NvsCredentialStore final : public ICredentialStore {
public:
    static constexpr const char* kNamespace = "tb_auth";
    static constexpr const char* kKeyDeviceName = "dev_name";
    static constexpr const char* kKeyAccessToken = "acc_tok";

    bool load(char* out_device_name,
              size_t device_name_size,
              char* out_access_token,
              size_t access_token_size) override;

    bool save(const char* device_name, const char* access_token) override;

    bool clear() override;
};

}  // namespace tb_auth
