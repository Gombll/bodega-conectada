package pe.sie.inventory.pos.seed;

import java.math.BigDecimal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import pe.sie.inventory.pos.catalog.CatalogDtos.CreateProductRequest;
import pe.sie.inventory.pos.catalog.Category;
import pe.sie.inventory.pos.catalog.CategoryRepository;
import pe.sie.inventory.pos.catalog.ProductService;
import pe.sie.inventory.pos.merchant.Merchant;
import pe.sie.inventory.pos.merchant.MerchantRepository;
import pe.sie.inventory.pos.security.Roles;
import pe.sie.inventory.pos.user.RoleRepository;
import pe.sie.inventory.pos.user.User;
import pe.sie.inventory.pos.user.UserRepository;

/**
 * Datos demo (perfil dev / pruebas). Las contraseñas salen de variables de entorno, nunca del código.
 * Comercio 1 tiene 5 productos con stock 20 (tabla de simulación §8 del informe).
 */
@Component
@ConditionalOnProperty(prefix = "app.seed", name = "enabled", havingValue = "true")
public class DataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final MerchantRepository merchantRepository;
    private final CategoryRepository categoryRepository;
    private final ProductService productService;
    private final PasswordEncoder passwordEncoder;
    private final String seedPassword;
    private final String systemUsername;
    private final String systemPassword;

    public DataSeeder(UserRepository userRepository, RoleRepository roleRepository,
                      MerchantRepository merchantRepository, CategoryRepository categoryRepository,
                      ProductService productService, PasswordEncoder passwordEncoder,
                      @Value("${app.seed.password:}") String seedPassword,
                      @Value("${app.system-user.username}") String systemUsername,
                      @Value("${app.system-user.password:}") String systemPassword) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.merchantRepository = merchantRepository;
        this.categoryRepository = categoryRepository;
        this.productService = productService;
        this.passwordEncoder = passwordEncoder;
        this.seedPassword = seedPassword;
        this.systemUsername = systemUsername;
        this.systemPassword = systemPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!systemPassword.isBlank() && !userRepository.existsByUsername(systemUsername)) {
            user(systemUsername, systemPassword, "Integración (middleware / simulador)", null, Roles.SISTEMA_EXTERNO);
            log.info("Usuario técnico '{}' creado", systemUsername);
        }
        if (merchantRepository.count() > 0) {
            return;
        }
        if (seedPassword.isBlank()) {
            log.warn("SEED_PASSWORD vacío: no se crean datos demo");
            return;
        }
        Merchant bodega = merchantRepository.save(new Merchant("Bodega San Miguel", "20123456789",
                "Av. Grau 123, Piura", "073-000001"));
        Merchant minimarket = merchantRepository.save(new Merchant("Minimarket El Sol", "20987654321",
                "Calle Lima 456, Piura", "073-000002"));

        user("admin", seedPassword, "Administrador general", null, Roles.ADMIN_GENERAL);
        user("operador", seedPassword, "Operador técnico", null, Roles.OPERADOR_TECNICO);
        user("admin.bodega", seedPassword, "Administrador Bodega San Miguel", bodega, Roles.ADMIN_COMERCIO);
        user("vendedor", seedPassword, "Vendedor Bodega San Miguel", bodega, Roles.VENDEDOR);
        user("admin.sol", seedPassword, "Administrador Minimarket El Sol", minimarket, Roles.ADMIN_COMERCIO);
        user("vendedor.sol", seedPassword, "Vendedor Minimarket El Sol", minimarket, Roles.VENDEDOR);

        Category bebidas = categoryRepository.save(new Category(bodega.getId(), "Bebidas"));
        Category abarrotes = categoryRepository.save(new Category(bodega.getId(), "Abarrotes"));
        product(bodega, bebidas, "AGUA-625", "Agua mineral 625 ml", "1.50");
        product(bodega, bebidas, "GASEOSA-500", "Gaseosa 500 ml", "2.50");
        product(bodega, abarrotes, "ARROZ-1KG", "Arroz extra 1 kg", "4.20");
        product(bodega, abarrotes, "LECHE-400", "Leche evaporada 400 g", "3.80");
        product(bodega, abarrotes, "GALLETA-SODA", "Galleta de soda x6", "1.20");

        Category snacks = categoryRepository.save(new Category(minimarket.getId(), "Snacks"));
        product(minimarket, snacks, "CHIFLES-150", "Chifles piuranos 150 g", "5.00");
        product(minimarket, snacks, "MANI-100", "Maní salado 100 g", "2.00");
        log.info("Datos demo creados: 2 comercios, 6 usuarios, 7 productos");
    }

    private void user(String username, String password, String fullName, Merchant merchant, String role) {
        User u = new User(username, passwordEncoder.encode(password), fullName, merchant);
        u.getRoles().add(roleRepository.findByName(role).orElseThrow());
        userRepository.save(u);
    }

    private void product(Merchant m, Category c, String sku, String name, String price) {
        productService.create(m.getId(), new CreateProductRequest(m.getId(), c.getId(), sku, name, null,
                new BigDecimal(price), 5, 20));
    }

}
