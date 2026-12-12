package com.isaccosta.carflow.security;

import com.isaccosta.carflow.security.dto.AuthResponse;
import com.isaccosta.carflow.security.dto.LoginRequest;
import com.isaccosta.carflow.tenant.Loja;
import com.isaccosta.carflow.tenant.LojaMembro;
import com.isaccosta.carflow.tenant.LojaMembroRepository;
import com.isaccosta.carflow.tenant.Role;
import com.isaccosta.carflow.tenant.Usuario;
import com.isaccosta.carflow.tenant.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

        @Mock
        private UsuarioRepository usuarioRepository;

        @Mock
        private LojaMembroRepository lojaMembroRepository;

        @Mock
        private PasswordEncoder passwordEncoder;

        @Mock
        private JwtService jwtService;

        @InjectMocks
        private AuthService authService;

        private Usuario validUser;
        private Loja validLoja;
        private LojaMembro validMembro;

        @BeforeEach
        void setUp() {
                ReflectionTestUtils.setField(authService, "accessTokenExpirationMs", 900000L);

                validUser = Usuario.builder()
                                .id(UUID.randomUUID())
                                .nome("Isac Costa")
                                .email("isac@carflow.com")
                                .senhaHash("$2a$10$hashSimuladoDoBcrypt")
                                .ativo(true)
                                .build();

                validLoja = Loja.builder()
                                .id(UUID.randomUUID())
                                .razaoSocial("CarFlow Ltda")
                                .nomeFantasia("CarFlow Matriz")
                                .cnpj("12345678000199")
                                .telefone("11999999999")
                                .slug("carflow-matriz")
                                .ativo(true)
                                .build();

                validMembro = LojaMembro.builder()
                                .id(UUID.randomUUID())
                                .loja(validLoja)
                                .usuario(validUser)
                                .role(Role.DONO)
                                .ativo(true)
                                .build();
        }

        @Test
        @DisplayName("Deve autenticar com sucesso e retornar loja ativa e lista de vínculos")
        void shouldAuthenticateSuccessfully() {
                LoginRequest request = new LoginRequest("isac@carflow.com", "SenhaCorreta@123");

                when(usuarioRepository.findByEmailIgnoreCase("isac@carflow.com"))
                                .thenReturn(Optional.of(validUser));
                when(passwordEncoder.matches("SenhaCorreta@123", validUser.getSenhaHash()))
                                .thenReturn(true);
                when(lojaMembroRepository.findActiveMembershipsByUsuarioId(validUser.getId()))
                                .thenReturn(List.of(validMembro));
                when(jwtService.generateAccessToken(validUser, validMembro))
                                .thenReturn("access-token-simulado");
                when(jwtService.generateRefreshToken(validUser, validMembro))
                                .thenReturn("refresh-token-simulado");

                AuthResponse response = authService.login(request);

                assertThat(response.accessToken()).isEqualTo("access-token-simulado");
                assertThat(response.refreshToken()).isEqualTo("refresh-token-simulado");
                assertThat(response.lojaAtualId()).isEqualTo(validLoja.getId());
                assertThat(response.roleAtual()).isEqualTo(Role.DONO);
                assertThat(response.lojas()).hasSize(1);
        }

        @Test
        @DisplayName("Deve lançar BadCredentialsException quando usuário não tiver nenhum vínculo ativo")
        void shouldFailWhenUserHasNoActiveMemberships() {
                LoginRequest request = new LoginRequest("isac@carflow.com", "SenhaCorreta@123");

                when(usuarioRepository.findByEmailIgnoreCase("isac@carflow.com"))
                                .thenReturn(Optional.of(validUser));
                when(passwordEncoder.matches("SenhaCorreta@123", validUser.getSenhaHash()))
                                .thenReturn(true);
                when(lojaMembroRepository.findActiveMembershipsByUsuarioId(validUser.getId()))
                                .thenReturn(List.of());

                assertThatThrownBy(() -> authService.login(request))
                                .isInstanceOf(BadCredentialsException.class)
                                .hasMessage("Credenciais inválidas");
        }

        @Test
        @DisplayName("Deve lançar BadCredentialsException quando a senha estiver incorreta")
        void shouldFailWhenPasswordIsIncorrect() {
                LoginRequest request = new LoginRequest("isac@carflow.com", "SenhaErrada");

                when(usuarioRepository.findByEmailIgnoreCase("isac@carflow.com"))
                                .thenReturn(Optional.of(validUser));
                when(passwordEncoder.matches("SenhaErrada", validUser.getSenhaHash()))
                                .thenReturn(false);

                assertThatThrownBy(() -> authService.login(request))
                                .isInstanceOf(BadCredentialsException.class)
                                .hasMessage("Credenciais inválidas");
        }

        @Test
        @DisplayName("Deve lançar BadCredentialsException quando o usuário não existir")
        void shouldFailWhenUserDoesNotExist() {
                LoginRequest request = new LoginRequest("inexistente@carflow.com", "123456");

                when(usuarioRepository.findByEmailIgnoreCase(anyString()))
                                .thenReturn(Optional.empty());

                assertThatThrownBy(() -> authService.login(request))
                                .isInstanceOf(BadCredentialsException.class)
                                .hasMessage("Credenciais inválidas");
        }

        @Test
        @DisplayName("Deve lançar BadCredentialsException quando o usuário estiver inativo")
        void shouldFailWhenUserIsInactive() {
                validUser.setAtivo(false);
                LoginRequest request = new LoginRequest("isac@carflow.com", "SenhaCorreta@123");

                when(usuarioRepository.findByEmailIgnoreCase("isac@carflow.com"))
                                .thenReturn(Optional.of(validUser));

                assertThatThrownBy(() -> authService.login(request))
                                .isInstanceOf(BadCredentialsException.class)
                                .hasMessage("Credenciais inválidas");
        }
}